<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Cover, CoverDetail } from '../api/yearbook.api'
import { defaultDedication, defaultDedicationTitle } from '../dedication'
import CoverSettings from './CoverSettings.vue'
import { paperDepth } from '../turnGeometry'
import CoverSwitch from './CoverSwitch.vue'
import BookEmblem from './BookEmblem.vue'
import TurningPage from './TurningPage.vue'
import { starShape, type StarSource } from './opening/yearbookStar'

const props = defineProps<{
  data?: CoverDetail
  error: string
  reducedMotion: boolean
  viewport: HTMLElement
  total?: number
  paperReady?: boolean
  closing?: boolean
}>()
const emit = defineEmits<{
  saved: [cover: Cover]
  retry: []
  mark: []
  settle: []
  close: []
  print: [source: StarSource]
  opened: []
}>()
const book = ref<HTMLElement>()
const step = ref<'closed' | 'spread' | 'revealing'>(props.closing ? 'spread' : 'closed')
const years = computed(() => {
  if (!props.data?.firstYear) return '私人年鉴'
  const { firstYear, lastYear } = props.data
  return firstYear === lastYear ? String(firstYear) : firstYear + ' — ' + lastYear
})
const turning = ref(!!props.closing)
const paper = ref<HTMLElement>()
const turnMs = 970
const revealMs = 1000
const sheet = ref({ width: props.viewport.clientWidth, height: props.viewport.clientHeight })
const single = computed(() => sheet.value.width < sheet.value.height * 1.3)
let observer: ResizeObserver | undefined
let timer: ReturnType<typeof setTimeout> | undefined
let startFrame = 0
const fastClose = ref(false)
const sealing = ref(false)
const closeMs = 810
function skip() {
  if (sealing.value) {
    clearTimeout(timer)
    turning.value = sealing.value = false
    fastClose.value = true
    startFrame = requestAnimationFrame(() => { fastClose.value = false })
  } else if (props.closing) {
    fastClose.value = true
    emit('settle')
  } else emit('close')
}

watch([() => props.data, () => props.error, () => props.paperReady], () => {
  if (!props.closing) return
  if (props.error) return skip()
  if (props.data && props.paperReady) emit('mark')
}, { flush: 'post' })

// 纸面干透后由封面直接合拢。封面内侧沿用风景，两页不再回到寄语。
watch(() => props.closing, closing => {
  if (closing) return
  clearTimeout(timer)
  const animate = !fastClose.value && !props.reducedMotion && !document.hidden
  sealing.value = turning.value = animate
  fastClose.value = !animate
  step.value = 'closed'
  if (animate) timer = setTimeout(() => { turning.value = sealing.value = false }, closeMs)
  else startFrame = requestAnimationFrame(() => { fastClose.value = false })
})

watch(turning, moving => {
  if (moving || step.value !== 'closed' || document.activeElement !== book.value) return
  void nextTick(() => book.value?.querySelector<HTMLButtonElement>('.cover')?.focus({ preventScroll: true }))
})
function pageSettled() {
  if (step.value === 'revealing') emit('opened')
}


// 封面和时间线共用同一块版面；星星以画布边框内的内容区为坐标系。
onMounted(() => {
  if (document.activeElement === document.body) book.value?.focus({ preventScroll: true })
  if (props.closing) timer = setTimeout(skip, 5000)
  observer = new ResizeObserver(([entry]) => {
    const { width, height } = entry.contentRect
    const old = sheet.value
    sheet.value = { width, height }
    // 正在弯折的纸背是旧尺寸下的刻度快照。改尺寸后直接交还真实画布，不能拉伸旧刻度。
    if ((props.closing || sealing.value || step.value === 'revealing') && (Math.abs(old.width - width) >= 1 || Math.abs(old.height - height) >= 1)) {
      skip()
    }
  })
  observer.observe(props.viewport)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  cancelAnimationFrame(startFrame)
  clearTimeout(timer)
})
watch(() => props.reducedMotion, reduced => {
  if (!reduced) return
  clearTimeout(timer)
  turning.value = false
  if (props.closing || sealing.value || step.value === 'revealing') skip()
})

// 首次绘制纸背时，显卡可能要先准备材质。只在掀页的短段内按实际出帧推进，
// 避免首帧耗时吞掉整段翻页；随后将切片和纸面明暗一起还给浏览器。
function startPageTurn() {
  if (!book.value || props.reducedMotion) return
  const animations = book.value.getAnimations({ subtree: true })
  animations.forEach(animation => {
    animation.pause()
    animation.currentTime = 0
  })
  let elapsed = 0
  let previous = performance.now()
  function lift() {
    const now = performance.now()
    elapsed += Math.min(now - previous, 32)
    previous = now
    animations.forEach(animation => { animation.currentTime = elapsed })
    if (elapsed < 120) startFrame = requestAnimationFrame(lift)
    else animations.forEach(animation => animation.play())
  }
  startFrame = requestAnimationFrame(lift)
}

function readSource(): StarSource | undefined {
  const selector = single.value ? '.page-seal path' : '.inside .emblem-star'
  const star = book.value?.querySelector(selector)?.getBoundingClientRect()
  const page = props.viewport.getBoundingClientRect()
  if (!star?.width) return
  return {
    x: star.left + star.width / 2 - page.left - props.viewport.clientLeft,
    y: star.top + star.height / 2 - page.top - props.viewport.clientTop,
    radius: star.height / 2,
  }
}
function turn(next: typeof step.value) {
  if (!props.data || turning.value) return
  if (next === 'revealing' && props.reducedMotion) return emit('close')
  const source = next === 'revealing' ? readSource() : undefined
  if (next === 'revealing' && !source) return emit('close')
  // 封面或“上一页”按钮将离开焦点序列；不干预导航栏和其他页面控件。
  const active = document.activeElement
  if (active && book.value?.contains(active) && (next === 'revealing' || active.closest('.cover, .previous, .letter'))) {
    book.value.focus({ preventScroll: true })
  }
  step.value = next
  if (props.reducedMotion) return
  turning.value = true
  if (source) {
    emit('print', source)
    void nextTick(startPageTurn)
  } else {
    timer = setTimeout(() => { turning.value = false }, turnMs)
  }
}

function advance() {
  turn(step.value === 'closed' ? 'spread' : 'revealing')
}
defineExpose({ advance, step, turning })
</script>

<template>
  <section ref="book" class="yearbook-opening" aria-label="年鉴封面与扉页" tabindex="0"
    :style="{ '--turn-time': (sealing ? closeMs : turnMs) + 'ms', '--reveal-time': revealMs + 'ms',
      '--edge': (2 + paperDepth(total ?? 0) * .31) + 'px' }"
    :class="[step, { single, turning, closing, sealing, waiting: closing, still: reducedMotion || fastClose }]"
    @pointerdown.stop="step === 'revealing' && $event.target === $event.currentTarget && skip()"
    @wheel.stop.passive="step === 'revealing' && skip()"
    @keydown.enter.self.exact.prevent="!$event.repeat && advance()"
    @keydown.space.self.exact.prevent="!$event.repeat && advance()"
    @keydown.esc.exact.stop.prevent="skip"
    @keydown.right.exact.prevent="!$event.repeat && advance()"
    @keydown.left.exact.prevent="!$event.repeat && step === 'spread' && turn('closed')">
    <header>
      <span class="cover-preference" :inert="closing || step === 'revealing'"><CoverSwitch /></span>
      <button v-if="!reducedMotion || step === 'closed' || !data" type="button" class="skip" @click="skip">
        {{ reducedMotion ? '进入长卷 →' : '跳过　×' }}
      </button>
    </header>
    <div v-if="!data" class="notice" role="status">
      <button v-if="error" type="button" @click="emit('retry')">封面读取失败，点击重试</button>
      <span v-else>正在取出年鉴…</span>
    </div>
    <template v-else>
      <div class="volume">
        <!-- 用真实翻页结束事件交接纸面，避免把生成切片的耗时算进动画。 -->
        <div class="flyleaf" @animationend.self="pageSettled">
          <section ref="paper" class="paper" :inert="closing || step !== 'spread'">
            <div class="letter" tabindex="0">
              <div class="letter-heading">
                <em>MyLife　 /　 序</em>
                <CoverSettings v-if="step === 'spread' && !closing" on-page @saved="emit('saved', $event)" />
              </div>
              <h2>{{ data.cover.dedicationTitle || defaultDedicationTitle }}</h2>
              <p>{{ data.cover.dedication || defaultDedication }}</p>
            </div>
            <svg v-if="single && !reducedMotion" class="page-seal" aria-hidden="true" viewBox="-16 -16 32 32">
              <path :d="starShape" />
            </svg>
            <span v-else-if="reducedMotion" aria-hidden="true">—　✧　—</span>
          </section>
          <TurningPage v-if="(step === 'revealing') && paper"
            :source="paper" :viewport="viewport" :duration="revealMs" />
        </div>
        <div class="leaf">
          <button type="button" class="cover" :inert="step !== 'closed'" :aria-label="reducedMotion ? '阅读序言' : '翻开封面'" @click="advance">
            <span aria-hidden="true" class="page-edge"></span>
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
      <footer v-if="step === 'spread' && !closing" :inert="turning">
        <button type="button" class="previous" :aria-disabled="turning" @click="turn('closed')">‹　封面</button>
        <button type="button" class="next" :aria-disabled="turning" @click="advance">{{ reducedMotion ? '进入长卷 →' : '继续浏览　→' }}</button>
      </footer>
    </template>
  </section>
</template>

<style scoped>
.yearbook-opening {
  --turn: var(--turn-time) cubic-bezier(.37,.03,.42,1);
  --round: var(--book-radius);
  position: absolute;
  inset: 0;
  z-index: 6;
  color: var(--ink);
  perspective: max(1500px, 285vw);
  container-type: size;
  font-family: var(--font-serif);
}
.yearbook-opening:focus { outline: none; }
button { border:none; color:inherit; background:none; font:550 14px var(--font-sans); min-height:40px; padding:0 15px }
header,footer {
  position: absolute;
  inset-inline: 0;
  display: flex;
  align-items: center;
  gap: 10px;
  z-index: 9;
}
header { bottom: calc(100% + 12px); justify-content: space-between; }
footer { top: calc(100% + 11px); justify-content: center; }
.skip,.previous,.next { border-radius: 24px; white-space: nowrap; }
.skip { background: var(--surface); color: var(--ink-2); }
.previous { color: var(--ink-2); }
.next { color: var(--bg); background: var(--ink); padding-inline: 22px; }
.notice { position:absolute; display:flex; align-items:center; justify-content:center; inset:0 }
@media (hover: hover) {
  .skip:hover,.previous:hover { color: var(--accent-deep); background: var(--surface-raised); }
  .next:hover { box-shadow: var(--shadow-card); }
}
@media (pointer: coarse) {
  button { min-height: 44px; }
}
@media (max-width: 420px) {
  .previous,.skip { padding-inline: 10px; }
  .next { padding-inline: 16px; }
}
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
  width:100%; height:100%; padding:6cqh 9% 5cqh 12%; color:var(--cover-foil,#ffdfa0); font-family:inherit;
  background:
    linear-gradient(90deg,var(--cover-spine,#181326), #ffffff21 2%,color-mix(in srgb,var(--cover-spine,#151027) 72%,transparent) 5.8%,#fff2 6.1%,transparent 7%),
    repeating-linear-gradient(0deg,#ffffff08 0 1px,transparent 1px 3px),
    repeating-linear-gradient(90deg,#0001 0 1px,transparent 1px 3px),
    radial-gradient(ellipse at 25% 20%,var(--cover-light,#554766),var(--cover-dark,#2b2340) 80%);
  box-shadow:2px 2px #efdaad,3px 3px #9d8b73,4px 4px var(--cover-spine,#43384d),3px 7px 11px #170f2652,12px 23px 44px #170f263d;
}
.cover::after { content:''; position:absolute; inset:4% 5% 4% 8%; border:1px solid color-mix(in srgb,var(--cover-foil,#d7b573) 57%,transparent); outline:1px solid color-mix(in srgb,var(--cover-foil,#d7b573) 32%,transparent); outline-offset:-8px; border-radius:2px }
i { font:italic 700 clamp(16px,4cqmin,32px) var(--font-numeral) }
strong { font:500 min(9cqmin,5cqw)/1.35 var(--font-serif); letter-spacing:.21em; padding-left:.21em; overflow-wrap:anywhere }
strong.long { font-size:min(6cqmin,3.6cqw); letter-spacing:.08em }
strong.extended { font-size:min(4.8cqmin,2.65cqw) }
small { font:600 clamp(11px,2.35cqmin,18px) var(--font-numeral); letter-spacing:.2em }
.emblem { display:block; width:80%; height:33cqh; min-height:0 }
.cover span { font-size:3.5cqmin }
.inside { --leaf-shade:var(--paper-fold) left center / 200% 100% no-repeat; }
.paper { --leaf-shade:var(--paper-fold) right center / 200% 100% no-repeat; }
.single :is(.inside,.paper) { --leaf-shade:var(--paper-edge); }
.inside {
  transform:rotateY(180deg); border-radius:var(--round) 2px 2px var(--round); color:#ac763f;
  background:var(--leaf-shade),var(--sheet); box-shadow:-2px 4px 4px #1d16282b,-6px 15px 30px #25192e21;
}
.paper {
  background:var(--leaf-shade),var(--sheet);
  padding:8cqh 12% 11cqh 14%; color:#493b4a; box-shadow:2px 4px 4px #1d16282b,6px 15px 30px #25192e21;
}
.page-seal { position: absolute; bottom: 3%; right: 9%; width: 28px; color: #b37740; fill: currentColor; }
.letter { width:100%; height:100%; overflow:auto; overscroll-behavior:contain; padding:4px; text-align:left }
.letter-heading { display:flex; justify-content:space-between; align-items:center; min-height:36px; gap:6px; }
@media(pointer:coarse) { .letter-heading { min-height:44px; } }
em,.paper span { color:#965c32; font:italic 500 clamp(12px,3cqmin,21px) var(--font-numeral) }
h2 { overflow-wrap:anywhere; color:#423449; margin:4cqh 0; font:600 clamp(18px,5cqmin,34px) var(--font-serif); letter-spacing:.07em }
p { white-space:pre-wrap; overflow-wrap:anywhere; font:500 clamp(15px,3.2cqmin,22px)/1.95 var(--font-serif) }
.paper span { position:absolute; bottom:4cqh; font-size:14px }
.closed:not(.turning) .flyleaf { visibility:hidden; }
.spread .leaf,.revealing .leaf { transform:translateZ(1px) rotateY(-180deg) }
.revealing .flyleaf {
  transform:translateZ(2px);
  animation:settle var(--reveal-time) linear both;
}
.revealing .flyleaf > .paper { visibility:hidden }
/* 纸背落稳后接回原画布，左侧衬页被覆盖前始终保持原样。 */
.revealing .inside { visibility:hidden; transition:visibility 0s calc(var(--reveal-time) * .93) }
@keyframes settle {
  0%, 93% { opacity:1; animation-timing-function:ease-in-out }
  100% { opacity:0 }
}
.waiting .volume, .closing .cover-preference, .closing .notice { visibility:hidden; }
.closing .paper { pointer-events:none; }
/* 合书前 volume 隐藏，不能依赖继承的 visibility 延迟消失。 */
.sealing .inside, .sealing .paper {
  background:var(--leaf-shade),var(--texture),
    var(--paper-impression,none) var(--print-side,left) center / var(--print-width,200%) 100% no-repeat,
    var(--paper-stock);
}
.sealing .paper { --print-side:right; }
.single.sealing .paper { --print-width:100%; }
.sealing :is(.inside,.paper) > *, .sealing .paper::before { visibility:hidden; }
.sealing .leaf { translate:0 0 4px; }
.sealing .cover :deep(.emblem-star) { animation:seal-light .5s ease-out .58s both; }
.closed .cover {
  box-shadow:0 2px #9d8766,0 4px var(--cover-spine,#352a42),3px 7px 11px #170f2652,12px 23px 44px #170f263d;
}
.cover .page-edge { display:none; }
.closed .cover .page-edge {
  display:block; position:absolute; top:var(--round); bottom:var(--round); left:100%;
  width:var(--edge); border-radius:0 4px 4px 0; pointer-events:none;
  background:linear-gradient(#392e47a6,transparent 5%,transparent 94%,#392e47a6),
    repeating-linear-gradient(90deg,#857768 0 1px,#b6a38a 1px 2px);
  box-shadow:2px 1px var(--cover-spine,#372c46),3px 3px 5px #170f2640;
}
.turning footer { opacity: 0; pointer-events: none; }
footer, .cover-preference { transition: opacity .19s ease; }
.revealing .cover-preference,.revealing .page-seal,.revealing .inside :deep(.emblem-star) { opacity: 0; }
@media (prefers-reduced-motion: no-preference) {
  .closed:not(.still) .cover :deep(.emblem-star) { animation: foil-glint 11s ease-in-out infinite; }
  .closed.turning:not(.still) .inside :deep(.emblem-star),
  .closed.turning:not(.still) .page-seal { animation: seal-light .38s ease-out both; }
  .spread:not(.still) .inside :deep(.emblem-star), .spread:not(.still) .page-seal {
    animation: source-glint .9s ease-out .7s both;
  }
}
@keyframes seal-light {
  0%, 24% { filter: drop-shadow(0 0 7px #eda236); fill:#ffdc81; }
}
@keyframes foil-glint {
  0%, 7%, 21%, 100% { filter: none; }
  13% { filter: drop-shadow(0 0 8px #ffc86d); }
}
@keyframes source-glint { to { filter: drop-shadow(0 0 7px #edaa41); } }
.cover::before, .paper::before {
  content:''; position:absolute; inset:0; pointer-events:none; border-radius:inherit;
  background:linear-gradient(90deg,#291a173d,#2a170c1c 65%,transparent);
  transition:opacity var(--turn);
}
.closed .cover::before {
  opacity: .78;
  background: radial-gradient(ellipse at 16% 0%, #ffd69e2c, transparent 70%);
}
.spread .paper::before { opacity:0 }
.revealing .paper::before { animation:fold-light .42s ease-in both }
@keyframes fold-light { from { opacity:0 } to { opacity:1 } }
.still * { transition:none !important }
@container (height < 270px) {
  .paper { padding: 5cqh 8% 10cqh 10%; }
  .letter { padding: 0 4px; scrollbar-width: thin; }
  em { font-size: 12px; }
  h2 { margin: 2cqh 0; }
  p { font-size: 14px; line-height: 1.6; }
  strong.extended { font-size: max(13px, 4.8cqmin); }
}
.single .volume { left:0 }
.single .emblem { width:96% }
.single.closed .volume { transform:none }
.single .inside { display:none }
.single.revealing:not(.closing) .flyleaf { animation-duration:calc(var(--reveal-time) * .78) }

.single .paper,.single .cover { border-radius:var(--round) }
.single .paper { padding-inline:9%; padding-bottom: max(38px, 11cqh); }
.single strong { font-size: min(10cqw, 9cqh) }
.single strong.long { font-size: min(7cqw, 6cqh) }
.single strong.extended { font-size: min(5.4cqw, 4.8cqh) }
:root.dark .yearbook-opening:not(.sealing) :is(.inside,.paper) {
  color:var(--ink);
}
:root.dark .yearbook-opening h2 { color:var(--ink); }
:root.dark .yearbook-opening :is(.inside,em,.page-seal,.paper span) { color:var(--warm); }
</style>
