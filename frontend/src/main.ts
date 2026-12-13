import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/dist/index.css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import '@fontsource-variable/noto-sans-sc'
import '@fontsource-variable/noto-serif-sc'
import '@/styles/variables.css'
import '@/styles/reset.css'
import '@/styles/global.css'
import '@/styles/transitions.css'
import '@/shared/composables/useTheme'

import App from '@/app/App.vue'
import router from '@/router'
import { mockApiEnabled } from '@/shared/api/config'
import http from '@/shared/api/http'
import { initializeReadingSize } from '@/shared/composables/useReadingSize'

async function boot() {
  initializeReadingSize()
  if (mockApiEnabled) {
    const [{ registerMock }, { mockAdapter }] = await Promise.all([
      import('@/shared/api/mock'), import('@/shared/api/mock/adapter'),
    ])
    registerMock()
    http.defaults.adapter = mockAdapter
  }
  createApp(App).use(createPinia()).use(router).mount('#app')
}

void boot()
