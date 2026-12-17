<script setup lang="ts">
import { onMounted, ref } from 'vue'

const props = defineProps<{ source: HTMLElement; viewport: HTMLElement; duration: number }>()
const sheet = ref<HTMLElement>()
const strips = 16
const samples = 48

// 纸张沿宽度弯曲。自由边先抬起，书脊附近稍后跟上。沿切线累加位置，
// 每段保持纸面原长，且转过书脊时始终位于左页前方。
function turnFrames(width: number) {
  const frames = Array.from({ length: strips }, () => [] as Keyframe[])
  const length = width / strips
  for (let frame = 0; frame <= samples; frame++) {
    const phase = Math.PI * frame / samples
    const bend = Math.sin(phase)
    let x = 0
    let z = 0
    for (let i = 0; i < strips; i++) {
      const angle = phase + bend * ((2 * i + 1) / strips - 1)
      frames[i].push({
        transform: `translate3d(${x}px,0,${z}px) rotateY(${-angle}rad)`,
      })
      x += length * Math.cos(angle)
      z += length * Math.sin(angle)
    }
  }
  return frames
}

// 印刷底图来自定位盒。复制曲线和日期，用户图片与天气留在真实画布。
function preparePrint(viewport: HTMLElement) {
  const bounds = viewport.getBoundingClientRect()
  const content = Array.from(viewport.querySelectorAll(
    ':scope > :is(.journey-route,.journey-node,.journey-label)',
  ), element => ({ element, rect: element.getBoundingClientRect() }))

  return (back: HTMLElement, edge: number, span: number) => {
    const print = viewport.cloneNode(false) as HTMLElement
    print.className = 'printed print-copy'
    print.removeAttribute('tabindex')
    print.style.width = bounds.width + 'px'
    print.style.left = -edge + 'px'
    for (const { element, rect } of content) {
      if (rect.right < bounds.left + edge - 6 || rect.left > bounds.left + edge + span + 6) continue
      const ink = element.cloneNode(true) as Element
      ink.querySelector('.kind-marks')?.remove()
      print.append(ink)
    }
    back.append(print)
  }
}

onMounted(() => {
  const root = sheet.value!
  const width = parseFloat(getComputedStyle(root).width)
  const print = preparePrint(props.viewport)
  const scrollTop = props.source.querySelector('.letter')?.scrollTop
  const frames = turnFrames(width)
  root.style.setProperty('--page-width', width + 'px')
  root.style.perspective = Math.max(width * 7, 1800) + 'px'

  // 仅在翻页期间复制当前排版，保留长序言的阅读位置。切片略有重叠，避免亚像素缝隙。
  root.querySelectorAll<HTMLElement>('.blade').forEach((blade, i) => {
    const page = props.source.cloneNode(true) as HTMLElement
    const surface = blade.querySelector<HTMLElement>('.surface')!
    surface.style.width = width + 'px'
    surface.style.left = -width * i / strips + 'px'
    surface.append(page)
    const span = width / strips + (i === strips - 1 ? 0 : 3)
    blade.style.width = span + 'px'
    print(blade.querySelector('.back')!, width - width * i / strips - span, span)
    blade.style.setProperty('--offset', width * i / strips + 'px')
    blade.animate(frames[i], {
      duration: props.duration, fill: 'both',
    })
  })
  if (scrollTop) root.querySelectorAll('.letter').forEach(el => { el.scrollTop = scrollTop })
})
</script>

<template>
  <div ref="sheet" class="sheet" aria-hidden="true" inert>
    <div v-for="i in strips" :key="i" class="blade">
      <div class="front"><div class="surface" /></div>
      <div class="back" />
    </div>
  </div>
</template>

<style scoped>
.sheet,.blade,.front,.surface,.back { position:absolute; inset:0 }
.sheet { perspective-origin:left center; pointer-events:none }
.blade { transform-origin:left center; transform-style:preserve-3d }
.front,.back { overflow:hidden; backface-visibility:hidden }
.back {
  transform:rotateY(180deg);
  background:linear-gradient(90deg,#f3e9d5,#fffbf1 22%,#f6efde 50%,#eee4cd 93%,#c5b49a);
  background-size:var(--page-width) 100%;
  background-position:right calc(-1 * var(--offset)) top;
}
:root.dark .back {
  background-image:linear-gradient(90deg, var(--surface),var(--surface-raised) 30%,var(--surface) 88%,var(--bg));
}
.blade:last-child .back {
  border-radius:var(--round) 0 0 var(--round);
  box-shadow:-14px 0 18px -10px #28192655;
}
</style>
