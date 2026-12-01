<template>
  <span class="account-avatar" aria-hidden="true"></span>
</template>

<style scoped>
.account-avatar {
  display: grid;
  flex: none;
  place-content: center;
  justify-items: center;
  gap: 2px;
  width: var(--account-avatar-size, 38px);
  aspect-ratio: 1;
  border: 1px solid color-mix(in srgb, var(--accent) 32%, var(--line));
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent-deep);
}
.account-avatar::before,
.account-avatar::after {
  content: '';
  border: 1.5px solid currentColor;
}
.account-avatar::before {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}
.account-avatar::after {
  width: 14px;
  height: 8px;
  border-radius: 8px 8px 4px 4px;
}
</style>
