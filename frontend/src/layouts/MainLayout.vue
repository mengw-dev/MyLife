<script setup lang="ts">
import ReadingLight from '@/shared/components/ReadingLight.vue'
import { computed, inject, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import AppHeader from '@/shared/components/AppHeader.vue'

import { bookPassageKey } from '@/modules/yearbook/useBookPassage'

const passage = inject(bookPassageKey)!
const route = useRoute()
const immersive = computed(() => Number(route.meta.depth) >= 1 && Number(route.meta.depth) <= 3)
const transition = ref('fade')
watch(() => Number(route.meta.depth ?? 1), (to, from) => {
  transition.value = to > from ? 'zoom-in' : to < from ? 'zoom-out' : 'fade'
})
</script>

<template>
  <div class="main-shell" :class="{ immersive, 'content-shell': route.meta.dayWorkspace || route.name === 'search' || route.name === 'account-settings' }">
  <ReadingLight v-if="!immersive" />
  <AppHeader />
  <main id="main-content" class="main-body">
    <RouterView v-slot="{ Component, route: current }">
      <Transition v-bind="passage" :name="transition">
        <component :is="Component" :key="Number(current.meta.depth) <= 3 ? 'timeline-journey' : current.path" />
      </Transition>
    </RouterView>
  </main>
  </div>
</template>

<style scoped>
.main-shell { isolation: isolate; }
.main-shell:has(.search-page.yearbook-frame) {
  display:grid; height:100dvh; min-height:calc(var(--header-height) + 515px);
  grid-template-rows:auto minmax(0,1fr);
}
.main-body:has(.search-page.yearbook-frame) { display:flex; min-height:0; }
.main-body { min-height: calc(100dvh - var(--header-height)); }
.main-shell.immersive, .main-shell:has(.day-page.yearbook-frame) { display:grid; grid-template-rows:auto minmax(0,1fr); min-height:100dvh; }
.main-shell:has(.day-page.yearbook-frame) { height:100dvh; min-height:calc(var(--header-height) + 470px); }
.immersive .main-body, .main-body:has(.day-page.yearbook-frame) { display:flex; min-height:0; }
@media (min-width:681px) and (min-height:620px) {
  .content-shell {
    display:grid;
    height:100dvh;
    grid-template-rows:auto minmax(0,1fr);
  }
  .content-shell .main-body {
    display:flex;
    min-height:0;
  }
}
/* 矮屏让时间线按剩余高度铺开；极矮窗口保留页面滚动，避免压扁纸页。 */
@media(max-height:615px) {
  .immersive .main-body { min-height:285px; }
}
</style>
