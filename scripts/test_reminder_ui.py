#!/usr/bin/env python3
"""在一次性 Android 模拟器上验证提醒界面；只依赖 Python 3 与 Android SDK。"""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import socket
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET


PACKAGE = "com.blodyblood.app"
PROFILES = {
    "regular-day": ("1080x2400", 420, "1.0", "no"),
    "regular-night": ("1080x2400", 420, "1.0", "yes"),
    "compact-day": ("840x1470", 420, "2.0", "no"),
    "compact-night": ("840x1470", 420, "2.0", "yes"),
}


def run(args, **kwargs):
    kwargs.setdefault("timeout", 60)
    return subprocess.run(args, check=True, capture_output=True, **kwargs)


class ReminderUiTest:
    def __init__(self, sdk, serial, output):
        self.adb = str(sdk / "platform-tools/adb")
        self.serial = serial
        self.output = output
        self.step = 0
        self.actions = []

    def shell(self, *args):
        return run([self.adb, "-s", self.serial, "shell", *args], text=True).stdout.strip()

    def record(self, action):
        self.actions.append(action)
        print(action, flush=True)

    def tree(self):
        # XML 中的 bounds 是 UI Automator 从实际窗口导出的可见边界。
        last_message = ""
        for attempt in range(3):
            self.shell("rm", "-f", "/sdcard/reminder-ui.xml")
            message = self.shell("uiautomator", "dump", "/sdcard/reminder-ui.xml")
            if "dumped to" in message:
                return ET.fromstring(self.shell("cat", "/sdcard/reminder-ui.xml"))
            last_message = message
            time.sleep(0.3 * (attempt + 1))
        raise AssertionError(f"无法读取实时界面: {last_message}")

    @staticmethod
    def bounds(node):
        return tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))

    def visible(self, node):
        if node is None or node.get("enabled") == "false":
            return False
        box = self.bounds(node)
        return len(box) == 4 and box[2] - box[0] >= 8 and box[3] - box[1] >= 8

    @staticmethod
    def find(root, text=None, desc=None, resource=None):
        for node in root.iter("node"):
            if text is not None:
                actual = node.get("text", "")
                if isinstance(text, re.Pattern):
                    if not text.fullmatch(actual):
                        continue
                elif actual != text:
                    continue
            if desc is not None and node.get("content-desc") != desc:
                continue
            if resource is not None and node.get("resource-id") != resource:
                continue
            return node
        return None

    def wait_visible(self, text=None, desc=None, resource=None, timeout=12):
        until = time.monotonic() + timeout
        while True:
            root = self.tree()
            node = self.find(root, text, desc, resource)
            if self.visible(node):
                self.record(f"可见: {text or desc or resource} {self.bounds(node)}")
                return root, node
            if time.monotonic() >= until:
                raise AssertionError(f"界面元素没有可见面积: {text or desc or resource}")

    def tap_node(self, root, node):
        assert self.visible(node), "不能点击不可见节点"
        parents = {child: parent for parent in root.iter() for child in parent}
        target = node
        while target.get("clickable") != "true" and target in parents:
            target = parents[target]
        assert target.get("clickable") == "true", f"没有可点击祖先: {node.attrib}"
        assert self.visible(target), "点击容器没有可见面积"
        # 点击文字的可见区域，不使用可能落在屏幕外的原始容器中心。
        x1, y1, x2, y2 = self.bounds(node)
        self.shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
        self.record(f"点击: {node.get('text') or node.get('content-desc') or node.get('resource-id')}")
        time.sleep(0.4)

    def tap(self, text=None, desc=None, resource=None):
        self.tap_node(*self.wait_visible(text, desc, resource))

    def scroll_to(self, text=None, direction="up", attempts=10, desc=None):
        label = text or desc
        for _ in range(attempts):
            root = self.tree()
            node = self.find(root, text=text, desc=desc)
            if self.visible(node):
                self.record(f"滚动后可见: {label} {self.bounds(node)}")
                return root, node
            containers = [n for n in root.iter("node") if n.get("scrollable") == "true" and self.visible(n)]
            assert containers, f"找不到可滚动区域: {label}"
            # 当前窗口的最内层滚动容器；弹窗存在时层级不包含背后页面。
            x1, y1, x2, y2 = self.bounds(containers[-1])
            x = (x1 + x2) // 2
            top, bottom = y1 + (y2 - y1) // 5, y2 - (y2 - y1) // 5
            start, end = (bottom, top) if direction == "up" else (top, bottom)
            self.shell("input", "swipe", str(x), str(start), str(x), str(end), "450")
            self.record(f"滑动: {direction}，查找 {label}")
        raise AssertionError(f"滚动后仍不可见: {label}")

    def scroll_tap(self, text=None, direction="up", desc=None):
        self.tap_node(*self.scroll_to(text=text, direction=direction, desc=desc))

    def scroll_to_switch(self, attempts=6):
        for _ in range(attempts):
            root = self.tree()
            switches = [n for n in root.iter("node") if n.get("checkable") == "true" and self.visible(n)]
            if switches:
                return root, switches
            containers = [n for n in root.iter("node") if n.get("scrollable") == "true" and self.visible(n)]
            if not containers:
                break
            x1, y1, x2, y2 = self.bounds(containers[-1])
            x = (x1 + x2) // 2
            top, bottom = y1 + (y2 - y1) // 5, y2 - (y2 - y1) // 5
            self.shell("input", "swipe", str(x), str(bottom), str(x), str(top), "450")
            self.record("滑动: up，查找系统权限开关")
        raise AssertionError("系统设置页找不到可见权限开关")

    def checkpoint(self, name):
        self.step += 1
        stem = self.output / f"{self.step:02d}-{name}"
        root = self.tree()
        ET.ElementTree(root).write(str(stem) + ".xml", encoding="utf-8", xml_declaration=True)
        png = run([self.adb, "-s", self.serial, "exec-out", "screencap", "-p"]).stdout
        Path(str(stem) + ".png").write_bytes(png)
        self.record(f"证据: {stem.name}")

    def open_reminders(self):
        self.shell("am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
        self.tap(desc="提醒")
        self.wait_visible(text="测量与用药提醒")

    def reset(self, notifications=False):
        self.shell("am", "force-stop", PACKAGE)
        assert self.shell("pm", "clear", PACKAGE) == "Success"
        self.shell("pm", "grant" if notifications else "revoke", PACKAGE,
                   "android.permission.POST_NOTIFICATIONS")
        self.shell("appops", "reset", PACKAGE)
        self.shell("appops", "set", PACKAGE, "SCHEDULE_EXACT_ALARM", "deny")
        self.shell("appops", "set", "--uid", PACKAGE, "SCHEDULE_EXACT_ALARM", "deny")
        self.open_reminders()

    def settings_target(self, kind):
        until = time.monotonic() + 12
        expected = "AppNotificationSettings" if kind == "notification" else "AlarmsAndReminders"
        spa_title = (re.compile(r".*(notification|通知).*", re.I)
                     if kind == "notification"
                     else re.compile(r"Alarms & reminders|闹钟和提醒", re.I))
        resumed = ""
        activity = ""
        matched_target = expected
        while True:
            activity = self.shell("dumpsys", "activity", "activities")
            resumed = "\n".join(line for line in activity.splitlines()
                                if re.search(r"topResumedActivity|mResumedActivity|^\s*ResumedActivity:", line))
            if "com.android.settings/" in resumed:
                if expected in resumed:
                    matched_target = expected
                    break
                # Android 14 的 SPA 设置框架会把精确闹钟等页托管在 SpaActivity 下，需要结合页面标题核对真实目标。
                if ".spa.SpaActivity" in resumed:
                    root = self.tree()
                    if self.visible(self.find(root, text=spa_title)) and self.visible(self.find(root, text="控糖伙伴")):
                        matched_target = f"SpaActivity({spa_title.pattern})"
                        break
            assert time.monotonic() < until, f"前台跳转目标不是 {expected}: {resumed.strip()}"
            time.sleep(0.3)
        self.wait_visible(text="控糖伙伴")
        (self.output / f"target-{kind}.txt").write_text(activity)
        self.record(f"系统设置目标正确: {matched_target}，应用为控糖伙伴")

    def wait_no_snackbar(self, timeout=6):
        pattern = re.compile(r"^(已保存|已添加|已更新|已删除|已开始|提醒已)")
        until = time.monotonic() + timeout
        while time.monotonic() < until:
            root = self.tree()
            if self.find(root, text=pattern) is None:
                return
            time.sleep(0.3)

    def row_action(self, title, attempts=8):
        for _ in range(attempts):
            root, label = self.scroll_to(title)
            top = self.bounds(label)[1]
            next_label = self.find(root, text="允许精确闹钟") if title == "允许通知" else None
            bottom = self.bounds(next_label)[1] if self.visible(next_label) else 100000
            # Compose 的无语义 Row 可能被 UI Automator 展平，按真实行坐标选择按钮。
            actions = [n for n in root.iter("node")
                       if n.get("text") in ("去开启", "去设置") and self.visible(n)
                       and top <= (self.bounds(n)[1] + self.bounds(n)[3]) // 2 < bottom]
            if len(actions) == 1:
                self.tap_node(root, actions[0])
                return
            assert len(actions) == 0, f"权限行出现多个按钮: {title}"
            # 小屏大字体下标题可能先露出边缘，按钮仍在折叠线下方，继续向上滑动一行。
            containers = [n for n in root.iter("node") if n.get("scrollable") == "true" and self.visible(n)]
            assert containers, f"权限行缺少唯一可见按钮且不可滚动: {title}"
            x1, y1, x2, y2 = self.bounds(containers[-1])
            x = (x1 + x2) // 2
            top_y, bottom_y = y1 + (y2 - y1) // 5, y2 - (y2 - y1) // 5
            self.shell("input", "swipe", str(x), str(bottom_y), str(x), str(top_y), "450")
            self.record(f"滑动: up，展开权限行按钮 {title}")
        raise AssertionError(f"权限行缺少唯一可见按钮: {title}")

    def permission_sheet(self, entry):
        self.reset()
        if entry == "banner":
            self.scroll_to("通知已关闭")
            self.scroll_tap("去设置")
        else:
            self.tap(desc="提醒设置")
        self.checkpoint(f"{entry}-opened")
        self.wait_visible(text="提醒设置")
        self.wait_visible(text="允许通知")
        self.wait_visible(text="完成")
        self.row_action("允许通知")
        self.settings_target("notification")
        self.checkpoint(f"{entry}-notification-settings")
        # 从真实系统通知页更改权限，然后返回原弹窗，验证 ON_RESUME 刷新。
        root, switches = self.scroll_to_switch()
        assert switches and switches[0].get("checked") == "false", "初始通知开关必须关闭"
        self.tap_node(root, switches[0])
        assert "granted=true" in self.shell("dumpsys", "package", PACKAGE).split(
            "android.permission.POST_NOTIFICATIONS:")[-1].splitlines()[0]
        self.shell("input", "keyevent", "KEYCODE_BACK")
        self.wait_visible(text="已开启，到点时可正常收到通知。")
        self.checkpoint(f"{entry}-notification-refreshed")
        self.row_action("允许精确闹钟")
        self.settings_target("alarm")
        self.checkpoint(f"{entry}-alarm-settings")
        root, switches = self.scroll_to_switch()
        assert switches and switches[0].get("checked") == "false", "初始精确闹钟开关必须关闭"
        self.tap_node(root, switches[0])
        self.shell("input", "keyevent", "KEYCODE_BACK")
        self.scroll_to("已开启，到点将使用精确闹钟调度。")
        self.wait_visible(text="完成")
        self.checkpoint(f"{entry}-alarm-refreshed")
        self.tap(text="完成")
        self.wait_visible(text="测量与用药提醒")
        root = self.tree()
        assert self.find(root, text="完成") is None, "完成按钮没有关闭弹窗"
        assert self.find(root, text="允许通知") is None, "权限正文仍覆盖页面"
        self.checkpoint(f"{entry}-dismissed")

    def adjacent(self):
        self.reset()
        self.tap(text="开始计时")
        self.wait_visible(text="这次是哪一餐？")
        self.scroll_tap("餐后 1 小时")
        self.scroll_tap("记为放纵餐")
        self.scroll_tap("开始 1 小时计时")
        self.wait_visible(text="开启通知提醒")
        self.checkpoint("timer-permission-dialog")
        self.tap(text="暂不开启")
        self.scroll_to("已记为放纵餐")
        self.checkpoint("timer-started")
        self.scroll_tap("取消计时")
        self.wait_visible(text="取消本次计时？")
        self.checkpoint("timer-cancel-dialog")
        self.tap(text="取消计时")
        self.wait_visible(text="开始计时")
        self.reset()
        self.tap(text="添加提醒")
        self.wait_visible(text="保存提醒")
        self.scroll_tap("打开系统通知设置")
        self.settings_target("notification")
        self.shell("input", "keyevent", "KEYCODE_BACK")
        self.wait_visible(text="保存提醒")
        self.checkpoint("editor-returned")
        # 实际保存、重新打开，再用删除确认取消与删除，验证相邻弹窗与可达按钮。
        self.tap(text="保存提醒")
        self.wait_visible(text="开启通知提醒")
        self.checkpoint("editor-permission-dialog")
        self.tap(text="暂不开启")
        self.wait_visible(text="测量与用药提醒")
        self.wait_no_snackbar()
        reminder_label = re.compile(r".*测血糖 · 每天")
        self.scroll_tap(reminder_label)
        self.wait_visible(text="编辑提醒")
        self.scroll_tap(desc="铃声")
        self.tap(desc="返回")
        self.wait_visible(text="放弃本次修改？")
        self.checkpoint("editor-discard-dialog")
        self.tap(text="继续编辑")
        self.wait_visible(text="编辑提醒")
        self.tap(desc="返回")
        self.tap(text="放弃修改")
        self.wait_visible(text="测量与用药提醒")
        self.scroll_tap(reminder_label)
        self.scroll_tap("删除提醒")
        self.wait_visible(text="删除这条提醒？")
        self.checkpoint("editor-delete-dialog")
        self.tap(text="取消")
        self.wait_visible(text="编辑提醒")
        self.scroll_tap("删除提醒")
        self.tap(text="删除")
        self.wait_visible(text="还没有定时提醒")
        self.checkpoint("editor-deleted")


def emulator_config(sdk, avd_name, directory):
    original = Path(os.environ.get("ANDROID_AVD_HOME", Path.home() / ".android/avd"))
    ini = original / f"{avd_name}.ini"
    config_path = original / f"{avd_name}.avd/config.ini"
    if ini.exists():
        for line in ini.read_text().splitlines():
            if line.startswith("path="):
                config_path = Path(line.split("=", 1)[1]) / "config.ini"
    config = dict(line.split("=", 1) for line in config_path.read_text().splitlines() if "=" in line)
    config.update({"AvdId": "ReminderUiTest", "avd.ini.displayname": "Reminder UI test",
                   "hw.sdCard": "no", "hw.camera.back": "none", "hw.camera.front": "none",
                   "fastboot.forceColdBoot": "yes", "fastboot.forceFastBoot": "no"})
    config.pop("sdcard.path", None)
    config.pop("sdcard.size", None)
    avd = directory / "ReminderUiTest.avd"
    avd.mkdir()
    (avd / "config.ini").write_text("\n".join(f"{k}={v}" for k, v in config.items()) + "\n")
    (directory / "ReminderUiTest.ini").write_text(f"avd.ini.encoding=UTF-8\npath={avd}\ntarget={config['target']}\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--avd", default="Pixel_7", help="仅复制此 AVD 配置，不使用原 AVD 数据")
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME"))
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--profile", choices=PROFILES, action="append")
    parser.add_argument("--case", choices=("banner", "gear", "adjacent"), action="append")
    args = parser.parse_args()
    if args.sdk is None:
        parser.error("需要 ANDROID_HOME 或 --sdk")
    args.sdk = args.sdk.resolve()
    assert args.apk.is_file(), "APK 不存在"
    args.output.mkdir(parents=True, exist_ok=True)
    assert not (args.output / "result.json").exists(), "输出目录已有结果，请使用新目录"
    profiles = args.profile or list(PROFILES)
    cases = args.case or ["banner", "gear", "adjacent"]
    results = {"apk": args.apk.name, "sha256": hashlib.sha256(args.apk.read_bytes()).hexdigest(),
               "profiles": profiles, "configurations": {}, "cases": [],
               "isolation": "fresh AVD data; network disabled"}
    with tempfile.TemporaryDirectory(prefix="blodyblood-reminder-ui-") as temp:
        directory = Path(temp)
        emulator_config(args.sdk, args.avd, directory)
        port = None
        # 只选择没有占用的模拟器端口，不停止或改动已存在的设备。
        for candidate in range(5580, 5680, 2):
            try:
                with socket.socket() as first, socket.socket() as second:
                    first.bind(("127.0.0.1", candidate))
                    second.bind(("127.0.0.1", candidate + 1))
                port = candidate
                break
            except OSError:
                continue
        assert port is not None, "没有空闲模拟器端口"
        serial = f"emulator-{port}"
        env = dict(os.environ, ANDROID_AVD_HOME=str(directory), ANDROID_HOME=str(args.sdk))
        emulator_log = (args.output / "emulator.log").open("w")
        process = subprocess.Popen([str(args.sdk / "emulator/emulator"), "-avd", "ReminderUiTest",
                                    "-port", str(port), "-no-window", "-no-audio", "-no-snapshot",
                                    "-wipe-data", "-gpu", "swiftshader_indirect"],
                                   env=env, stdout=emulator_log, stderr=subprocess.STDOUT)
        test = ReminderUiTest(args.sdk, serial, args.output)
        try:
            print(f"启动一次性模拟器 {serial}", flush=True)
            until = time.monotonic() + 180
            while True:
                assert process.poll() is None, "模拟器启动失败，请查看 emulator.log"
                try:
                    if test.shell("getprop", "sys.boot_completed") == "1":
                        break
                except subprocess.CalledProcessError:
                    pass
                assert time.monotonic() < until, "模拟器启动超时"
                time.sleep(1)
            assert test.shell("getprop", "ro.kernel.qemu") == "1"
            test.shell("svc", "wifi", "disable")
            test.shell("svc", "data", "disable")
            test.shell("settings", "put", "global", "window_animation_scale", "0")
            test.shell("settings", "put", "global", "transition_animation_scale", "0")
            test.shell("settings", "put", "global", "animator_duration_scale", "0")
            test.shell("input", "keyevent", "KEYCODE_WAKEUP")
            test.shell("wm", "dismiss-keyguard")
            results["api"] = test.shell("getprop", "ro.build.version.sdk")
            assert int(results["api"]) >= 33, "权限回归需要 Android 13 或以上"
            run([test.adb, "-s", serial, "install", "-t", str(args.apk.resolve())])
            for profile in profiles:
                size, density, font, night = PROFILES[profile]
                test.shell("wm", "size", size)
                test.shell("wm", "density", str(density))
                test.shell("settings", "put", "system", "font_scale", font)
                test.shell("cmd", "uimode", "night", night)
                results["configurations"][profile] = {
                    "size": test.shell("wm", "size"),
                    "density": test.shell("wm", "density"),
                    "font_scale": test.shell("settings", "get", "system", "font_scale"),
                    "night": test.shell("cmd", "uimode", "night"),
                }
                for case in cases:
                    output = args.output / profile / case
                    output.mkdir(parents=True)
                    test.output, test.step, test.actions = output, 0, []
                    result = {"profile": profile, "case": case, "passed": False}
                    print(f"运行 {profile} / {case}", flush=True)
                    try:
                        if case == "adjacent":
                            test.adjacent()
                        else:
                            test.permission_sheet(case)
                        result["passed"] = True
                    except Exception as error:
                        result["error"] = f"{type(error).__name__}: {error}"
                        print(result["error"], flush=True)
                        try:
                            test.checkpoint("failure")
                        except Exception as evidence_error:
                            result["evidence_error"] = str(evidence_error)
                    finally:
                        (output / "actions.txt").write_text("\n".join(test.actions) + "\n")
                        results["cases"].append(result)
        finally:
            # 所有设置与测试数据只在一次性数据盘内；退出后销毁，不改原 AVD。
            process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=10)
            emulator_log.close()
            log_path = args.output / "emulator.log"
            log_path.write_text(log_path.read_text().replace(str(directory), "<temporary-avd>")
                                .replace(str(args.sdk), "<android-sdk>")
                                .replace(str(Path.home()), "~"))
            (args.output / "result.json").write_text(json.dumps(results, ensure_ascii=False, indent=2) + "\n")
    passed = sum(case["passed"] for case in results["cases"])
    expected = len(profiles) * len(cases)
    print(f"通过 {passed}/{expected}；证据目录: {args.output}", flush=True)
    return 0 if passed == expected else 1


if __name__ == "__main__":
    raise SystemExit(main())
