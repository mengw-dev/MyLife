export const weatherLabels = {
  SUNNY: '晴天', CLOUDY: '多云', OVERCAST: '阴天', FOG: '雾',
  LIGHT_RAIN: '小雨', HEAVY_RAIN: '大雨', THUNDERSTORM: '雷雨',
  LIGHT_SNOW: '小雪', HEAVY_SNOW: '大雪', WINDY: '大风', RAINBOW: '雨后彩虹',
} as const

export type WeatherCode = keyof typeof weatherLabels

export function isWeatherCode(value: unknown): value is WeatherCode {
  return typeof value === 'string' && Object.prototype.hasOwnProperty.call(weatherLabels, value)
}
