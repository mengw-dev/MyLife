import { shallowRef, watch, type Ref } from 'vue'
import { makePaperImpression, type PaperImpression } from './paperImpression'

export function usePaperScenery(viewport: Ref<HTMLElement | undefined>, preparing: Ref<boolean>,
  width: Ref<number>, height: Ref<number>) {
  const paper = shallowRef<PaperImpression>()
  watch([viewport, preparing, width, height], ([element, ready, w, h], _, cleanup) => {
    if (!element || !ready) return
    paper.value = undefined
    const scene = element.querySelector<HTMLElement>('.journey-scenery') ?? element
    let timer = 0
    const prepare = () => {
      window.clearTimeout(timer)
      timer = window.setTimeout(() => {
        const stock = getComputedStyle(element).getPropertyValue('--surface').trim()
        paper.value = makePaperImpression(element, { width: w, height: h }, stock)
      }, 65)
    }
    const observer = new MutationObserver(prepare)
    observer.observe(scene, { subtree: true, childList: true, attributes: true, attributeFilter: ['data-paper-layer', 'src'] })
    scene.addEventListener('load', prepare, true)
    prepare()
    cleanup(() => {
      window.clearTimeout(timer)
      observer.disconnect()
      scene.removeEventListener('load', prepare, true)
    })
  }, { flush: 'post' })
  return paper
}
