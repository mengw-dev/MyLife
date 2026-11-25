export function validatePasswordLength(_rule: unknown, value: unknown, callback: (error?: Error) => void) {
  if (typeof value !== 'string' || value.length < 8 || value.length > 64) {
    callback(new Error('请输入 8–64 个字符'))
    return
  }
  if (new TextEncoder().encode(value).length > 72) {
    callback(new Error('密码超过 72 字节，请缩短一些。中文和表情通常占多个字节。'))
    return
  }
  callback()
}
