<script setup lang="ts">
import { ref } from 'vue'
import AppDialog from '@/shared/components/AppDialog.vue'
import WeatherLabel from '@/shared/components/WeatherLabel.vue'
import { weatherLabels, type WeatherCode } from '@/shared/types/weather'

const code = defineModel<WeatherCode | null>()
const open = ref(false)
function select(value: WeatherCode | null) {
  code.value = value
  open.value = false
}
</script>

<template>
  <button type="button" class="pick" aria-haspopup="dialog" @click="open = true">
    <WeatherLabel v-if="code" :key="code" :code="code" />
    <span v-else>＋ 天气</span>
  </button>
  <AppDialog :visible="open" title="那时的天气" width="440px" @close="open = false">
    <div class="choices">
      <button v-for="(_, key) in weatherLabels" :key="key" type="button"
        :aria-pressed="key === code" @click="select(key)"><WeatherLabel :code="key" /></button>
      <button type="button" :aria-pressed="!code" @click="select(null)">不记录</button>
    </div>
  </AppDialog>
</template>

<style scoped>
button { border:0; background:none; min-height:44px; border-radius:10px; color:var(--muted); font:var(--type-meta); }
.choices { display:grid; grid-template-columns:repeat(auto-fit,minmax(98px,1fr)); gap:6px; }
.choices button { min-height:58px; }
button:hover, button[aria-pressed=true] { background:var(--accent-soft); }
button[aria-pressed=true] { box-shadow:inset 0 0 0 1px var(--accent); }
</style>
