<script setup lang="ts">
import { Pouring } from '@element-plus/icons-vue'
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
  <AppDialog :icon="Pouring" :visible="open" title="那时的天气" width="440px" @close="open = false">
    <div class="choices">
      <button v-for="(_, key) in weatherLabels" :key="key" type="button"
        :aria-pressed="key === code" @click="select(key)"><WeatherLabel :code="key" /></button>
      <button type="button" :aria-pressed="!code" @click="select(null)">不记录</button>
    </div>
  </AppDialog>
</template>

<style scoped>
button { border:0; background:none; min-height:44px; border-radius:10px; color:var(--muted); font:var(--type-meta); }
.pick { border:1px solid var(--line); border-radius:24px; padding:5px 12px; }
.choices { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px; }
.choices button {
  min-height:54px;
  background:var(--bg-soft);
  border:1px solid var(--line);
  border-radius:12px;
}
@media(max-width:355px) {
  .choices { grid-template-columns:repeat(2,minmax(0,1fr)); }
}
button.pick:hover, .choices button:hover, .choices button[aria-pressed=true] { background:var(--accent-soft); }
button[aria-pressed=true] { box-shadow:inset 0 0 0 1px var(--accent); }
</style>
