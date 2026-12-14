<script setup>
// Light snowfall for the Christmas theme: CSS-only, behind nothing clickable (pointer-events: none),
// and switched off for people who ask their system for less motion.
const FLAKES = Array.from({ length: 22 }, (_, i) => {
  // Deterministic spread instead of Math.random(): the same page looks the same on every visit.
  const r = (n) => ((i * 9301 + n * 49297) % 233280) / 233280
  return {
    i,
    style: {
      left: `${Math.round(r(1) * 100)}%`,
      width: `${3 + Math.round(r(2) * 4)}px`,
      height: `${3 + Math.round(r(2) * 4)}px`,
      animationDuration: `${10 + Math.round(r(3) * 10)}s`,
      animationDelay: `-${Math.round(r(4) * 20)}s`,
      '--drift': `${Math.round(r(5) * 60) - 30}px`,
    },
  }
})
</script>

<template>
  <div class="snow" aria-hidden="true">
    <span v-for="f in FLAKES" :key="f.i" class="flake" :style="f.style"></span>
  </div>
</template>
