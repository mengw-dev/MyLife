import { smooth } from '@/modules/timeline/components/opening/starlightTiming'

type Box = Pick<DOMRect, 'left' | 'top' | 'width' | 'height'>
type Seal = ReturnType<typeof prepareSeal>

function div(parent: HTMLElement, style: Partial<CSSStyleDeclaration> = {}) {
  const el = document.createElement('div')
  Object.assign(el.style, style)
  parent.append(el)
  return el
}

// 两半仍是用户眼前的正文。只留在内存中的离场图层，既不生成截图，也不写出记录。
export function copyPage(view: HTMLElement, parent: HTMLElement, width: number, height: number, left = 0) {
  const clone = view.cloneNode(true) as HTMLElement
  // cloneNode 只复制画布尺寸，保留风景和天气在离开瞬间的画面。
  const canvases = view.querySelectorAll('canvas')
  clone.querySelectorAll('canvas').forEach((canvas, index) => {
    const original = canvases[index]
    if (original?.width && original.height) canvas.getContext('2d')?.drawImage(original, 0, 0)
  })
  const images = view.querySelectorAll('img')
  clone.querySelectorAll('img').forEach((img, i) => {
    if (!images[i]?.complete || !images[i]?.naturalWidth) img.style.visibility = 'hidden'
    else img.loading = 'eager'
  })
  clone.querySelectorAll('[id]').forEach(el => el.removeAttribute('id'))
  clone.removeAttribute('id')
  clone.removeAttribute('data-yearbook-page')
  clone.removeAttribute('data-book-index')
  // 副本和原页同时存在时，不能让同名分类单选框互相取消选中。
  clone.querySelectorAll('input[type="radio"]').forEach(input => input.removeAttribute('name'))
  Object.assign(clone.style, { position: 'absolute', inset: '0 auto auto ' + left + 'px',
    width: width + 'px', height: height + 'px',
    minHeight: '0', maxHeight: 'none', margin: '0', isolation: 'isolate', overflow: 'hidden' })
  parent.append(clone)
  const originals = Array.from(view.querySelectorAll<HTMLElement>('*')).filter(el => el.scrollTop)
  const copies = Array.from(clone.querySelectorAll<HTMLElement>('*'))
  if (originals.length) {
    const all = Array.from(view.querySelectorAll<HTMLElement>('*'))
    originals.forEach(el => { const copy = copies[all.indexOf(el)]; if (copy) copy.scrollTop = el.scrollTop })
  }
}

export function sealPlacement(source: Box, cover: Box, phase: number) {
  const progress = smooth(phase)
  const spine = source.left + source.width / 2
  return {
    left: spine + (cover.left - spine) * progress,
    top: source.top + (cover.top - source.top) * progress,
    scaleX: 1 + (cover.width / (source.width / 2) - 1) * progress,
    scaleY: 1 + (cover.height / source.height - 1) * progress,
    angle: 180 * smooth(phase / .97),
  }
}

export function prepareSeal(view: HTMLElement) {
  const rect = view.getBoundingClientRect()
  if (!rect.width || !rect.height) return
  const single = window.innerWidth < 900
  const source = single ? { left: rect.left - rect.width, top: rect.top,
    width: rect.width * 2, height: rect.height } : rect
  const ghost = div(document.body, { position: 'fixed', inset: '0', zIndex: '60', pointerEvents: 'none',
    overflow: 'hidden', isolation: 'isolate' })
  ghost.className = 'book-seal'
  ghost.setAttribute('aria-hidden', 'true')
  ghost.inert = true
  const stage = div(ghost, { position: 'absolute', left: source.left + 'px', top: source.top + 'px',
    width: source.width + 'px', height: source.height + 'px', transformOrigin: '50% 0%',
    perspective: Math.max(1800, 2.8 * source.width) + 'px' })
  const right = div(stage, { position: 'absolute', inset: '0', clipPath: 'inset(0 0 0 50%)' })
  copyPage(view, right, rect.width, rect.height, single ? rect.width : 0)
  const leaf = div(stage, { position: 'absolute', inset: '0 50% 0 0',
    transformOrigin: 'right center', transformStyle: 'preserve-3d' })
  const left = div(leaf, { position: 'absolute', inset: '0 -100% 0 0', clipPath: 'inset(0 50% 0 0)',
    backfaceVisibility: 'hidden' })
  if (!single) copyPage(view, left, rect.width, rect.height)
  let inside: HTMLElement | undefined
  let destination: HTMLElement | undefined
  let target: DOMRect | undefined

  function prepareCover(cover: HTMLElement) {
    const opening = cover.closest<HTMLElement>('.yearbook-opening')
    if (!opening) return false
    const bounds = opening.getBoundingClientRect()
    const rect = cover.getBoundingClientRect()
    if (!(rect.width && rect.height)) return false
    target = rect
    destination = cover
    const bed = div(leaf, { position: 'absolute', inset: '0', transform: 'rotateY(180deg)',
      backfaceVisibility: 'hidden' })
    const front = opening.cloneNode(false) as HTMLElement
    front.className = 'yearbook-opening closed still' + (opening.classList.contains('single') ? ' single' : '')
    front.removeAttribute('tabindex')
    Object.assign(front.style, { inset: '0', width: bounds.width + 'px', height: bounds.height + 'px',
      transformOrigin: 'left top', transform: `scale(${source.width / 2 / rect.width},${source.height / rect.height})` })
    const face = cover.cloneNode(true) as HTMLElement
    face.removeAttribute('aria-label')
    face.tabIndex = -1
    Object.assign(face.style, { width: rect.width + 'px', height: rect.height + 'px', bottom: 'auto', right: 'auto' })
    front.append(face)
    bed.append(front)
    if (single) inside = div(leaf, { position: 'absolute', inset: '0', borderRadius: '14px 2px 2px 14px',
      background: 'var(--sheet)', backfaceVisibility: 'hidden', opacity: '0' })
    return true
  }

  function paint(progress: number) {
    if (!target) return
    const pose = sealPlacement(source, target, progress)
    stage.style.transform = `translate(${pose.left - source.left - source.width / 2}px,${pose.top - source.top}px) scale(${pose.scaleX},${pose.scaleY})`
    stage.style.perspective = pose.angle >= 179.5 ? 'none' : Math.max(1800, 2.8 * source.width) + 'px'
    leaf.style.transform = `rotateY(${pose.angle}deg)`
    if (inside) inside.style.opacity = String(smooth(progress / .31))
  }

  function remove() {
    ghost.remove()
    destination?.closest<HTMLElement>('.journey-page')?.removeAttribute('data-sealing')
  }
  return { prepareCover, paint, remove }
}

export type { Seal }
