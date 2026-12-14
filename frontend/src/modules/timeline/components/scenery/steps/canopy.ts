// 八幅同机位插画中，枝条都位于右上方。按各自的蓝天色域分出枝叶，保留枝间的云纹。
// 只在新画面载入时读取一次像素。滑动时仅合成前景层。
export function separateCanopy(pixels: Uint8ClampedArray, width: number, height: number) {
  const night = pixels[2] < 160
  const stride = width * 4
  const sky = pixels.slice()
  const mask = new Uint8Array(width * height)

  for (let y = 0; y < height - 3; y++) {
    for (let x = 0; x < width; x++) {
      // 左侧枝梢短，右侧垂枝更低。边界之外的星点、云带始终留在底层。
      if (y > height * (x < width * .75 ? .74 : .93)) continue
      const index = y * width + x
      const i = index * 4
      const red = pixels[i], green = pixels[i + 1], blue = pixels[i + 2]
      const branch = night
        ? blue - Math.max(red, green) < 25 || blue < 87 || blue > 127
        : blue - red < 44 || blue < 221
      if (branch) {
        // 包住抗锯齿边缘，避免细枝移动后留下一圈轮廓。
        if (y > 0) mask[index - width] = 1
        mask[index] = mask[index + width] = 1
      }
    }
  }

  // 画面底边是无枝叶的天空。只在枝叶遮住的位置，沿列插值补出被风吹开后的天空。
  for (let x = 0; x < width; x++) {
    let y = 0
    while (y < height) {
      const start = y
      while (y < height && mask[y * width + x]) y++
      const below = (y * width + x) * 4
      const above = start ? ((start - 1) * width + x) * 4 : below
      for (let row = start; row < y; row++) {
        const t = (row - start + 1) / (y - start + 1)
        const i = row * stride + x * 4
        for (let channel = 0; channel < 3; channel++) {
          sky[i + channel] = pixels[above + channel] * (1 - t) + pixels[below + channel] * t
        }
      }
      if (y < height) pixels[below + 3] = 0
      y++
    }
  }
  // 枝条较粗时，相邻列的采样高度不同。只在补色区横向平滑，原有云纹保持逐像素不变。
  const row = new Uint8ClampedArray(stride)
  for (let y = 0; y < height; y++) {
    const offset = y * stride
    row.set(sky.subarray(offset, offset + stride))
    for (let x = 0; x < width; x++) {
      if (!mask[y * width + x]) continue
      const left = Math.max(0, x - 8)
      const right = Math.min(width - 1, x + 8)
      for (let channel = 0; channel < 3; channel++) {
        let sum = 0
        for (let k = left; k <= right; k++) sum += row[k * 4 + channel]
        sky[offset + x * 4 + channel] = sum / (right - left + 1)
      }
    }
  }
  return sky
}
