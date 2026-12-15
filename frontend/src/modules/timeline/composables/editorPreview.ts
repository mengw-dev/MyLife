import type { ComputedRef, InjectionKey, ShallowRef } from 'vue'
import type { TimelineEdit } from '../utils/preview'

export const editorPreviewKey: InjectionKey<ShallowRef<ComputedRef<TimelineEdit> | null>> = Symbol('editorPreview')
export const openDiaryPreviewKey: InjectionKey<() => void> = Symbol('openDiaryPreview')
