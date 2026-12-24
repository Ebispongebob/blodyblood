const form = document.querySelector('form')
const result = document.querySelector('#result')
const review = document.querySelector('#review')
const row = document.querySelector('#saved')
const instruction = document.querySelector('#instruction')
const times = {'空腹':'07:10','早餐后':'09:30','午餐前':'11:50'}

function describe(action) {
  const period = form.elements.period.value
  instruction.textContent = `这次示例是 ${times[period]} 的${period}测量。${action}`
}

function start() {
  describe('选一个示例值，确认测量时段，再点「保存记录」。')
}

if (form && result && review && row && instruction) {
  start()
  form.onchange = start

  form.onsubmit = event => {
    event.preventDefault()
    const {value, period} = Object.fromEntries(new FormData(form))
    row.textContent = times[period] + '　' + period + '　' + value + ' mmol/L'
    row.hidden = true
    form.hidden = true
    result.hidden = false
    describe('点「回看记录」查看刚才保存的数值。')
    review.focus()
  }

  review.onclick = () => {
    row.hidden = false
    review.hidden = true
    describe('点「再试一次」可以换个时段或数值。')
    row.focus()
  }

  document.querySelector('#again').onclick = () => {
    result.hidden = true
    review.hidden = false
    row.textContent = ''
    form.reset()
    start()
    form.hidden = false
    form.querySelector('input:checked').focus()
  }
}

const eyeBtn = document.querySelector('#widget-eye')
const glucoseEl = document.querySelector('#widget-glucose')
const captionEl = document.querySelector('#widget-caption')

if (eyeBtn && glucoseEl && captionEl) {
  eyeBtn.onclick = () => {
    const shown = eyeBtn.getAttribute('aria-pressed') === 'true'
    const next = !shown
    eyeBtn.setAttribute('aria-pressed', String(next))
    glucoseEl.textContent = next ? '6.8' : '•••'
    glucoseEl.dataset.masked = String(!next)
    captionEl.textContent = next ? '已显示示例值 · 点击眼睛隐藏' : '默认隐私遮蔽 · 点击眼睛切换'
  }
}
