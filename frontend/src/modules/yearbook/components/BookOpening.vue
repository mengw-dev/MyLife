<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useResource } from '@/shared/composables/useResource'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import { yearbookApi } from '../api/yearbook.api'
import CoverSwitch from './CoverSwitch.vue'
import BookEmblem from './BookEmblem.vue'
import TurningPage from './TurningPage.vue'
import FountainPen from './opening/FountainPen.vue'
import { raisedPen, restingPen } from './opening/penMotion'

const props = defineProps<{ page: HTMLElement }>()
const emit = defineEmits<{ close: []; print: []; opened: [] }>()
const dialog = ref<HTMLDialogElement>()
const viewport = props.page.querySelector<HTMLElement>('.journey-viewport')
const step = ref<'closed' | 'spread' | 'revealing'>('closed')
const { data, error, retry } = useResource(yearbookApi.cover)
const years = computed(() => {
  if (!data.value?.firstYear) return '私人年鉴'
  const { firstYear, lastYear } = data.value
  return firstYear === lastYear ? String(firstYear) : firstYear + ' — ' + lastYear
})
let observer: ResizeObserver | undefined
const turning = ref(false)
const paper = ref<HTMLElement>()
const turnMs = 970
const revealMs = 1000
const sheet = ref({ width: 0, height: 0 })
const pen = computed(() => step.value === 'revealing' ? raisedPen(sheet.value) : restingPen(sheet.value))
let timer: ReturnType<typeof setTimeout> | undefined
// 把书脊对齐真实画布。翻完最后一页时直接露出下层的交互场景，不缩放图片。
function align() {
  if (!viewport || !dialog.value) return
  const { top, left, width, height } = viewport.getBoundingClientRect()
  const y = Math.max(60, Math.min(top, window.innerHeight - 300))
  const pageHeight = Math.min(height, window.innerHeight - y - 56)
  sheet.value = { width, height: pageHeight }
  Object.assign(dialog.value.style, {
    left: left + 'px', top: y + 'px', width: width + 'px',
    height: pageHeight + 'px',
  })
}
onMounted(() => {
  if (!viewport) return emit('close')
  align()
  dialog.value?.showModal()
  // 初始焦点留在整本年鉴上，按回车翻页，避免误触自动显示开关。
  dialog.value?.focus({ preventScroll: true })
  observer = new ResizeObserver(align)
  observer.observe(viewport)
  window.addEventListener('resize', align)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  window.removeEventListener('resize', align)
  clearTimeout(timer)
  dialog.value?.close()
})
function turn(next: typeof step.value) {
  if (!data.value || turning.value) return
  step.value = next
  if (reducedMotion.value) {
    if (next === 'revealing') emit('close')
    return
  }
  // 翻到一半时忽略连击，避免封面和扉页同时绕书脊转动。
  turning.value = true
  if (next === 'revealing') {
    emit('print')
    // 窄屏只展示单页。纸边翻出视口后即可交还操作，不必等它在屏外落平。
    const single = dialog.value!.clientWidth / dialog.value!.clientHeight < 1.3
    timer = setTimeout(() => emit('opened'), single ? revealMs * .79 : revealMs)
  } else {
    timer = setTimeout(() => { turning.value = false }, turnMs)
  }
}
function advance() {
  turn(step.value === 'closed' ? 'spread' : 'revealing')
}
</script>

<template>
  <dialog ref="dialog" class="yearbook-dialog" aria-label="年鉴封面与扉页"
    :style="{ '--turn-time': turnMs + 'ms', '--reveal-time': revealMs + 'ms' }" :class="[step, { still: reducedMotion }]"
    @keydown.enter.self.prevent="advance" @keydown.space.self.prevent="advance"
    @cancel.prevent="emit('close')" @keydown.right.exact.prevent="advance"
    @keydown.left.exact.prevent="step === 'spread' && turn('closed')">
    <header>
      <CoverSwitch />
      <button class="skip" @click="emit('close')">跳过　×</button>
    </header>
    <div v-if="!data" class="notice" role="status">
      <button v-if="error" @click="retry">封面读取失败，点击重试</button>
      <span v-else>正在取出年鉴…</span>
    </div>
    <template v-else>
      <div class="volume">
        <div class="flyleaf">
          <section ref="paper" class="paper" :inert="step !== 'spread'">
            <div class="letter" tabindex="0">
              <em>MyLife　 /　 序</em>
              <h2>写给未来的自己</h2>
              <p>{{ data.cover.dedication || '愿你翻开这本年鉴时，依然记得那些平凡日子里的小事。' }}</p>
            </div>
            <span v-if="reducedMotion" aria-hidden="true">—　✧　—</span>
          </section>
          <TurningPage v-if="step === 'revealing' && paper && viewport"
            :source="paper" :viewport="viewport" :duration="revealMs" />
        </div>
        <div class="leaf">
          <button class="cover" :inert="step !== 'closed'" aria-label="翻开封面" @click="advance">
            <i>MyLife</i>
            <strong :class="{ long: data.cover.title.length > 6, extended: data.cover.title.length > 14 }">{{ data.cover.title }}</strong>
            <small>{{ years }}</small>
            <BookEmblem />
            <span aria-hidden="true">✧</span>
          </button>
          <div class="inside" aria-hidden="true">
            <BookEmblem /><i>MyLife</i><small>{{ years }}</small>
          </div>
        </div>
      </div>
      <FountainPen v-if="step !== 'closed' && !reducedMotion" class="letter-pen" :pose="pen" />
      <footer>
        <button v-if="step === 'spread'" class="previous" :aria-disabled="turning" @click="turn('closed')">‹　封面</button>
        <button class="next" :aria-disabled="turning" @click="advance">{{ step === 'closed' ? '翻开年鉴' : '继续浏览' }}　→</button>
      </footer>
    </template>
  </dialog>
</template>

<style scoped>
dialog {
  --turn:var(--turn-time) cubic-bezier(.37,.03,.42,1);
  --round:clamp(14px,2vw,28px);
  position:fixed; margin:0; padding:0; max-width:none; max-height:none;
  border:none; background:none; overflow:visible; color:var(--ink);
  perspective:max(1500px,285vw); container-type:size; font-family:var(--font-serif);
}
dialog:focus { outline:none }
dialog::backdrop {
  background:color-mix(in srgb,var(--bg) 87%,transparent);
  backdrop-filter:blur(14px); transition:opacity var(--turn-time) ease-in-out;
}
:global(body:has(.yearbook-dialog[open])) { overflow:hidden }
button { border:none; color:inherit; background:none; font:550 14px var(--font-sans); min-height:36px; padding:0 15px }
header { position:absolute; bottom:calc(100% + 9px); inset-inline:0; display:flex; align-items:center; justify-content:space-between; gap:8px }
.skip { border-radius:22px; background:var(--surface); white-space:nowrap }
.previous { position:absolute; right:calc(50% + 78px); white-space:nowrap }
@media (max-width:420px) { .previous { right:calc(50% + 65px); padding-inline:8px } }
.notice,footer { position:absolute; display:flex; align-items:center; justify-content:center; inset:0 }
footer { inset:calc(100% + 12px) 0 auto; gap:10px }
.next { color:var(--bg); background:var(--ink); border-radius:24px; padding:0 22px }
.volume,.leaf,.flyleaf,.paper,.cover,.inside { position:absolute; inset:0; border-radius:2px var(--round) var(--round) 2px }
.volume { left:50%; transform-style:preserve-3d; transition:transform var(--turn); pointer-events:none }
.cover,.paper { pointer-events:auto }
.closed .volume { transform:translateX(-50%) }
.leaf {
  transform-style:preserve-3d; transform-origin:left center; transition:transform var(--turn);
  transform:translateZ(1px) rotateY(0deg);
}
.flyleaf { isolation:isolate }
.cover,.inside,.paper { display:flex; flex-direction:column; align-items:center; justify-content:center; gap:4cqh; backface-visibility:hidden }
.cover {
  width:100%; height:100%; padding:6cqh 9% 5cqh 12%; color:#ffdfa0; font-family:inherit;
  background:
    linear-gradient(90deg,#181326, #ffffff21 2%,#151027b8 5.8%,#fff2 6.1%,transparent 7%),
    repeating-linear-gradient(0deg,#ffffff08 0 1px,transparent 1px 3px),
    repeating-linear-gradient(90deg,#0001 0 1px,transparent 1px 3px),
    radial-gradient(ellipse at 25% 20%,#554766,#2b2340 80%);
  box-shadow:2px 2px #efdaad,4px 5px #9d8b73,6px 7px #43384d,0 23px 60px #170f2640;
}
.cover::after { content:''; position:absolute; inset:4% 5% 4% 8%; border:1px solid #d7b57391; outline:1px solid #d7b57352; outline-offset:-8px; border-radius:2px }
i { font:italic 700 clamp(16px,4cqmin,32px) var(--font-numeral) }
strong { font:500 min(9cqmin,5cqw)/1.35 var(--font-serif); letter-spacing:.21em; padding-left:.21em; overflow-wrap:anywhere }
strong.long { font-size:min(6cqmin,3.6cqw); letter-spacing:.08em }
strong.extended { font-size:min(4.8cqmin,2.65cqw) }
small { font:600 clamp(11px,2.35cqmin,18px) var(--font-numeral); letter-spacing:.2em }
.emblem { display:block; width:80%; height:33cqh; min-height:0 }
.cover span { font-size:3.5cqmin }
.inside {
  transform:rotateY(180deg); border-radius:var(--round) 2px 2px var(--round); color:#ac763f;
  background:linear-gradient(90deg,#ede3cf,#f9f2e2 55%,#efe5d2 93%,#c7b79f); box-shadow:-2px 4px 4px #1d16282b;
}
.paper {
  background:linear-gradient(90deg,#d2c6b3,#f3eddf 6%,#fffcf4 65%,#f8f2e5);
  padding:8cqh 12% 11cqh 14%; color:#493b4a; box-shadow:2px 4px 4px #1d16282b;
}
.yearbook-dialog:not(.still) .paper { padding-bottom:clamp(65px,19cqh,105px) }
.letter-pen {
  transition:transform .87s cubic-bezier(.37,.05,.16,1),filter .26s ease-out;
  animation:pen-arrive .36s ease-out .5s backwards;
}
@keyframes pen-arrive {
  from { opacity:0; translate:8px -6px }
}
.letter { width:100%; height:100%; overflow:auto; overscroll-behavior:contain; padding:4px; text-align:left }
em,.paper span { color:#965c32; font:italic 500 clamp(12px,3cqmin,21px) var(--font-numeral) }
h2 { color:#423449; margin:4cqh 0; font:600 clamp(18px,5cqmin,34px) var(--font-serif); letter-spacing:.07em }
p { white-space:pre-wrap; overflow-wrap:anywhere; font:500 clamp(15px,3.2cqmin,22px)/1.95 var(--font-serif) }
.paper span { position:absolute; bottom:4cqh; font-size:14px }
.closed .flyleaf { visibility:hidden; transition:visibility 0s var(--turn-time) }
.spread .leaf,.revealing .leaf { transform:translateZ(1px) rotateY(-180deg) }
.revealing .flyleaf {
  transform:translateZ(2px);
  animation:settle var(--reveal-time) linear both;
}
.revealing .flyleaf > .paper { visibility:hidden }
/* 纸背落稳后接回原画布，左侧衬页被覆盖前始终保持原样。 */
.revealing .inside { visibility:hidden; transition:visibility 0s calc(var(--reveal-time) * .93) }
.revealing::backdrop { transition-duration:.32s }
@keyframes settle {
  0%, 93% { opacity:1; animation-timing-function:ease-in-out }
  100% { opacity:0 }
}
.revealing::backdrop,.revealing footer,.revealing header { opacity:0; pointer-events:none }
.revealing footer,.revealing header { transition:opacity .23s }
.cover::before, .paper::before {
  content:''; position:absolute; inset:0; pointer-events:none; border-radius:inherit;
  background:linear-gradient(90deg,#291a173d,#2a170c1c 65%,transparent);
  transition:opacity var(--turn);
}
.closed .cover::before,.spread .paper::before { opacity:0 }
.revealing .paper::before { animation:fold-light .42s ease-in both }
@keyframes fold-light { from { opacity:0 } to { opacity:1 } }
.still *,.still::backdrop { transition:none !important }
@container (aspect-ratio < 1.3) {
  .volume { left:0 }
  .emblem { width:96% }
  .closed .volume { transform:none }
  .inside { display:none }
  .revealing .flyleaf { animation-duration:calc(var(--reveal-time) * .78) }
  .letter-pen { transition-duration:.68s,.26s }
  .paper,.cover { border-radius:18px }
  .paper { padding-inline:9% }
  strong { font-size:10cqw }
  strong.long { font-size:7cqw }
  strong.extended { font-size:5.4cqw }
}
</style>
