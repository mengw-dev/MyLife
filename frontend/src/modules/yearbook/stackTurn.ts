import { copyPage } from './bookSeal'
import { paperDepth, turnAngle, type turnPlan } from './turnGeometry'

function panel(parent: HTMLElement, style: Partial<CSSStyleDeclaration> = {}) {
  const node = document.createElement('div')
  Object.assign(node.style, { position: 'absolute', inset: '0' }, style)
  parent.append(node)
  return node
}

// 只复制当前可见的两端。风景纸样已是画布，cloneNode 不会保留它的像素。
function printFace(source: HTMLElement, container: HTMLElement, half = false, right = false) {
  const { width, height } = source.getBoundingClientRect()
  if (source instanceof HTMLCanvasElement) {
    const image = source.cloneNode(false) as HTMLCanvasElement
    image.removeAttribute('style')
    image.removeAttribute('class')
    Object.assign(image.style, { position: 'absolute', inset: right ? '0 auto 0 -100%' : '0 auto 0 0',
      width: half ? '200%' : '100%', height: '100%' })
    image.getContext('2d')?.drawImage(source, 0, 0)
    container.append(image)
  } else {
    copyPage(source, container, width, height, right ? -width / 2 : 0)
  }
}

export function captureSpread(source: HTMLElement, plan: ReturnType<typeof turnPlan>) {
  const box = source.getBoundingClientRect()
  if (!box.width || !box.height) return
  const single = window.innerWidth < 900
  const forward = plan.forward
  const stage = panel(document.body, {
    position: 'fixed', zIndex: '61', pointerEvents: 'none', inset: 'auto',
    top: box.top + 'px', left: box.left + 'px', width: box.width + 'px', height: box.height + 'px',
    overflow: 'hidden', borderRadius: getComputedStyle(source).borderRadius, background: 'var(--surface)',
    perspective: Math.max(1800, box.width * 3) + 'px',
  })
  stage.inert = true
  stage.className = 'turning-spread'
  stage.setAttribute('aria-hidden', 'true')
  const still = panel(stage, { overflow: 'hidden' })
  printFace(source, still)
  const stack = panel(stage, {
    inset: single ? '0' : forward ? '0 0 0 50%' : '0 50% 0 0',
    transformOrigin: single || forward ? 'left center' : 'right center',
    transformStyle: 'preserve-3d',
  })
  const depth = paperDepth(plan.count - 1)
  function face(page: HTMLElement, back: boolean) {
    const right = forward !== back
    const surface = panel(stack, {
      backfaceVisibility: 'hidden', background: 'var(--surface)', overflow: 'hidden',
      transform: (back ? 'rotateY(180deg) ' : '') + 'translateZ(' + depth / 2 + 'px)',
    })
    printFace(page, surface, !single, !single && right)
    return panel(surface, { background: 'linear-gradient(' + (right ? 90 : 270) +
      'deg,#1b101f50,transparent 15%,#fff6da19 68%,#241a2a26)', opacity: '0' })
  }
  const frontShade = !single || forward ? face(source, false) : undefined
  const edge = panel(stack, {
    inset: '0 auto 0 ' + (single || forward ? '100%' : '0'), width: depth + 'px',
    transform: 'translateX(-50%) rotateY(90deg)',
    background: 'repeating-linear-gradient(90deg,transparent 0 3px,color-mix(in srgb,var(--ink) 12%,transparent) 3px 4px),var(--surface)',
  })
  edge.hidden = depth < 1
  function start(target: HTMLElement) {
    const backShade = single ? (!forward ? face(target, false) : undefined) : face(target, true)
    // 底下直接露出真实目标页，旧纸面只保留尚未翻过的半边。
    stage.style.background = 'transparent'
    if (single && forward) still.hidden = true
    if (!single) still.style.clipPath = forward ? 'inset(0 50% 0 0)' : 'inset(0 0 0 50%)'
    const align = () => {
      const bounds = target.getBoundingClientRect()
      Object.assign(stage.style, { top: bounds.top + 'px', left: bounds.left + 'px',
        width: bounds.width + 'px', height: bounds.height + 'px' })
    }
    align()
    // 手机内容随图片加载增高时，用同一张底纸补齐边缘。
    const observer = new ResizeObserver(align)
    observer.observe(target)
    still.style.backgroundColor = 'var(--surface)'
    function paint(t: number) {
      const angle = turnAngle(t)
      const rotation = single ? (forward ? -angle / 2 : (angle - 180) / 2) : forward ? -angle : angle
      stack.style.transform = 'rotateY(' + rotation + 'deg)'
      const lift = Math.sin(Math.PI * t)
      for (const shade of [frontShade, backShade]) if (shade) shade.style.opacity = String(lift)
      stack.style.boxShadow = '0 0 ' + lift * 32 + 'px rgb(20 12 25 / ' + lift * .32 + ')'
      if (single && !forward) still.style.opacity = String(1 - t ** 4)
    }
    paint(0)
    return { paint, observer }
  }
  let motion: ReturnType<typeof start> | undefined
  return {
    turn(target: HTMLElement) { motion = start(target); return motion.paint },
    remove() { motion?.observer.disconnect(); stage.remove() },
  }
}
