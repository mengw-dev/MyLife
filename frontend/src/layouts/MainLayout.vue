<script setup lang="ts">
import ReadingLight from '@/shared/components/ReadingLight.vue'
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import AppHeader from '@/shared/components/AppHeader.vue'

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
      <Transition :name="transition" mode="out-in">
        <component :is="Component" :key="Number(current.meta.depth) <= 3 ? 'timeline-journey' : current.path" />
      </Transition>
    </RouterView>
  </main>
  </div>
</template>

<style scoped>
.main-shell { isolation: isolate; }
.main-body { min-height: calc(100dvh - var(--header-height)); }
.main-shell.immersive { display:grid; grid-template-rows:auto minmax(0,1fr); min-height:100dvh; }
.immersive .main-body { display:flex; min-height:0; }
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
@media(max-width:600px), (max-height:620px) { .main-shell.immersive { height:auto; min-height:100dvh; }.immersive .main-body { min-height:540px; } }
</style>
