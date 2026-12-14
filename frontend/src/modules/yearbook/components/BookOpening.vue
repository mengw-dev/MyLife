<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useResource } from '@/shared/composables/useResource'
import { reducedMotion } from '@/shared/composables/useMotionPreference'
import { yearbookApi } from '../api/yearbook.api'
import BookEmblem from './BookEmblem.vue'

const props = defineProps<{ page: HTMLElement }>()
const emit = defineEmits<{ close: [] }>()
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
let timer: ReturnType<typeof setTimeout> | undefined
// 把书脊对齐真实画布。翻完最后一页时直接露出下层的交互场景，不缩放图片。
function align() {
  if (!viewport || !dialog.value) return
  const { top, left, width, height } = viewport.getBoundingClientRect()
  const y = Math.max(48, top)
  Object.assign(dialog.value.style, {
    left: left + 'px', top: y + 'px', width: width + 'px',
    height: Math.min(height, window.innerHeight - y - 56) + 'px',
  })
}
onMounted(() => {
  if (!viewport) return emit('close')
  align()
  dialog.value?.showModal()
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
function advance() {
  if (!data.value || step.value === 'revealing') return
  if (step.value === 'closed') {
    step.value = 'spread'
    return
  }
  if (reducedMotion.value) return emit('close')
  step.value = 'revealing'
  timer = setTimeout(() => emit('close'), 950)
}
</script>

<template>
  <dialog ref="dialog" class="yearbook-dialog" aria-label="年鉴封面与扉页" :class="[step, { still: reducedMotion }]"
    @cancel.prevent="emit('close')" @keydown.right.prevent="advance"
    @keydown.left.prevent="step === 'spread' && (step = 'closed')">
    <button class="skip" @click="emit('close')">跳过　×</button>
    <div v-if="!data" class="notice" role="status">
      <button v-if="error" @click="retry">封面读取失败，点击重试</button>
      <span v-else>正在取出年鉴…</span>
    </div>
    <template v-else>
      <div class="volume">
        <section class="paper" :inert="step !== 'spread'">
          <div class="letter" tabindex="0">
            <em>MyLife　 /　 序</em>
            <h2>写给未来的自己</h2>
            <p>{{ data.cover.dedication || '愿你翻开这本年鉴时，依然记得那些平凡日子里的小事。' }}</p>
          </div>
          <span aria-hidden="true">—　✧　—</span>
        </section>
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
      <footer>
        <button v-if="step === 'spread'" @click="step = 'closed'">‹　封面</button>
        <button class="next" autofocus @click="advance">{{ step === 'closed' ? '翻开年鉴' : '继续浏览' }}　→</button>
      </footer>
    </template>
  </dialog>
</template>

<style scoped>
dialog {
  --turn:.86s cubic-bezier(.42,0,.16,1);
  --round:clamp(14px,2vw,28px);
  position:fixed; margin:0; padding:0; max-width:none; max-height:none;
  border:none; background:none; overflow:visible; color:var(--ink);
  perspective:240vw; container-type:size; font-family:var(--font-serif);
}
dialog::backdrop {
  background:color-mix(in srgb,var(--bg) 87%,transparent);
  backdrop-filter:blur(16px); transition:opacity .85s;
}
:global(body:has(.yearbook-dialog[open])) { overflow:hidden }
button { border:none; color:inherit; background:none; font:550 14px var(--font-sans); min-height:36px; padding:0 15px }
.skip { position:absolute; bottom:calc(100% + 7px); right:0; border-radius:22px; background:var(--surface) }
.notice,footer { position:absolute; display:flex; align-items:center; justify-content:center; inset:0 }
footer { inset:calc(100% + 12px) 0 auto; gap:10px }
.next { color:var(--bg); background:var(--ink); border-radius:24px; padding:0 22px }
.volume,.leaf,.paper,.cover,.inside { position:absolute; inset:0; border-radius:2px var(--round) var(--round) 2px }
.volume { left:50%; transform-style:preserve-3d; transition:transform var(--turn); pointer-events:none }
.cover,.paper { pointer-events:auto }
.closed .volume { transform:translateX(-50%) }
.leaf,.paper { transform-origin:left; transition:transform var(--turn) }
.leaf { transform-style:preserve-3d; transform:translateZ(1px) }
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
.letter { width:100%; height:100%; overflow:auto; overscroll-behavior:contain; padding:4px; text-align:left }
em,.paper span { color:#965c32; font:italic 500 clamp(12px,3cqmin,21px) var(--font-numeral) }
h2 { color:#423449; margin:4cqh 0; font:600 clamp(18px,5cqmin,34px) var(--font-serif); letter-spacing:.07em }
p { white-space:pre-wrap; overflow-wrap:anywhere; font:500 clamp(15px,3.2cqmin,22px)/1.95 var(--font-serif) }
.paper span { position:absolute; bottom:4cqh; font-size:14px }
.closed .paper { visibility:hidden; transition:visibility 0s .86s }
.spread .leaf,.revealing .leaf { transform:rotateY(-180deg) }
.revealing .paper { transform:rotateY(-180deg); transition:transform var(--turn) }
.revealing .inside { animation:uncover .5s .32s ease-out both }
@keyframes uncover {
  from { clip-path:inset(0); filter:brightness(1) }
  to { clip-path:inset(0 100% 0 0); filter:brightness(.76) }
}
.revealing::backdrop,.revealing footer,.revealing .skip { opacity:0; pointer-events:none }
.revealing footer,.revealing .skip { transition:opacity .23s }
.still *,.still::backdrop { transition:none !important }
@container (aspect-ratio < 1.3) {
  .volume { left:0 }
  .emblem { width:96% }
  .closed .volume { transform:none }
  .inside { display:none }
  .paper,.cover { border-radius:18px }
  .paper { padding-inline:9% }
  strong { font-size:10cqw }
  strong.long { font-size:7cqw }
  strong.extended { font-size:5.4cqw }
}
</style>
