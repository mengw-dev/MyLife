// 保留右上角的入画方向。竖屏多留一段枝梢，宽屏让出更多天空。
// 窄屏将枝根延伸到画外，保持花叶比例。返回值以整个时间线视口为坐标系。
export function canopyLayout(width: number, height: number) {
  const inset = Math.min(.42, Math.max(.35, .28 + width / Math.max(1, height) * .08))
  const left = width * inset
  const span = Math.max(width * 1.02 - left, Math.min(height * .8, width * 1.55))
  const depth = Math.min(height * .27, span * .195)
  return { left, top: -depth * .1, width: span, height: depth }
}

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
      const bottom = x < width * .15 ? .5 : x < width * .75 ? .74 : .93
      if (y > height * bottom) continue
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
        if (x > 0) mask[index - 1] = 1
        if (x + 1 < width) mask[index + 1] = 1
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
  // 细枝边缘的压缩色块会延伸到遮罩之外，在原位置连同周围几个像素一起柔化。
  const blend = mask.slice()
  for (let i = 0; i < mask.length; i++) {
    if (!mask[i]) continue
    const x = i % width
    blend.fill(1, i - Math.min(5, x), i + Math.min(6, width - x))
  }
  smoothSky(sky, blend, width, height)
  return sky
}

// 缩短枝条后露出的天空更宽。两次滑动平均消除竖纹，云带和星点保留原色。
function smoothSky(sky: Uint8ClampedArray, mask: Uint8Array, width: number, height: number) {
  const stride = width * 4
  const row = new Uint8ClampedArray(stride)
  const radius = Math.max(1, Math.round(width * .04))
  for (let y = 0; y < height; y++) {
    const offset = y * stride
    for (let pass = 0; pass < 2; pass++) {
      row.set(sky.subarray(offset, offset + stride))
      for (let channel = 0; channel < 3; channel++) {
        let sum = 0
        for (let x = -radius; x < width; x++) {
          if (x + radius < width) sum += row[(x + radius) * 4 + channel]
          if (x > radius) sum -= row[(x - radius - 1) * 4 + channel]
          if (x < 0 || !mask[y * width + x]) continue
          const count = Math.min(width, x + radius + 1) - Math.max(0, x - radius)
          sky[offset + x * 4 + channel] = sum / count
        }
      }
    }
  }
}
