<script setup lang="ts">
import { useTheme } from '@/shared/composables/useTheme'
import morning from '../assets/lake-journal-morning.webp'
import dusk from '../assets/lake-journal-dusk.webp'

const { isDark } = useTheme()
</script>

<template>
  <div class="landscape">
    <div class="painting">
      <img :src="isDark ? dusk : morning" width="1402" height="1122"
        alt="远山倒映在湖里，有人坐在木栈桥尽头，低头在摊开的本子上写日记。">
    </div>
  </div>
</template>

<style scoped>
.landscape { position:absolute; inset:0; container-type:size; }
/* 画布和水面共用坐标。窄屏优先保留右侧写字的人，横幅优先保留远岸与手中的日记。 */
.painting {
  position:absolute;
  width:max(100cqw, 125cqh);
  aspect-ratio:5 / 4;
  left:66%;
  top:50%;
  transform:translate(-66%, -50%);
  pointer-events:none;
}
.painting img { display:block; width:100%; height:100%; }
@media (max-width:780px) {
  .painting { top:58%; transform:translate(-66%, -58%); }
}
</style>
