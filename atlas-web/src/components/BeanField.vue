<script setup>
import { onMounted, onUnmounted, ref, shallowRef } from 'vue'

// The coffee beans behind every page. Each bean drifts a few pixels and rocks around an off-centre point,
// with its own timing, so the field moves like beans floating on a cup; three depths (far, mid, near)
// differ in size, strength and how far they follow the mouse, which gives a soft parallax.
// Only transforms and opacity are animated (no repaint, the compositor does the work), nothing takes clicks,
// and people who ask their system for less motion get the same field standing still.
const DEPTHS = [
  { name: 'far', upTo: 0.4, width: [12, 15], drift: [3, 5], sway: [6, 12] },
  { name: 'mid', upTo: 0.75, width: [16, 19], drift: [4, 7], sway: [8, 16] },
  { name: 'near', upTo: 1, width: [20, 25], drift: [6, 10], sway: [10, 20] },
]
const PAD = 40

const root = ref(null)
const layers = shallowRef([])

// Seeded random numbers: the same window size always gives the same field, so nothing jumps on reload.
function seeded(seed) {
  let a = seed >>> 0
  return () => {
    a = (a + 0x6d2b79f5) >>> 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

const between = ([lo, hi], r) => lo + (hi - lo) * r
const px = (n) => `${n.toFixed(1)}px`

function layout(width, height) {
  const w = width + PAD * 2
  const h = height + PAD * 2
  // About 200 beans whatever the screen, never closer than 72 px apart.
  const cell = Math.max(72, Math.sqrt((w * h) / 200))
  const cols = Math.ceil(w / cell)
  const rows = Math.ceil(h / cell)
  const rand = seeded(cols * 7919 + rows)
  const byDepth = DEPTHS.map((d) => ({ name: d.name, beans: [] }))
  for (let row = 0; row < rows; row++) {
    for (let col = 0; col < cols; col++) {
      if (rand() < 0.12) continue // a few gaps keep it from looking like a grid
      const pick = rand()
      const depth = DEPTHS.findIndex((d) => pick < d.upTo)
      const d = DEPTHS[depth]
      const size = between(d.width, rand())
      const angle = rand() * Math.PI * 2
      const drift = between(d.drift, rand())
      const sway = between(d.sway, rand()) * (rand() < 0.5 ? -1 : 1)
      const driftTime = 7 + rand() * 6
      const swayTime = 9 + rand() * 8
      byDepth[depth].beans.push({
        k: `${row}-${col}`,
        style: {
          left: px((col + 0.15 + rand() * 0.7) * cell - PAD),
          top: px((row + 0.15 + rand() * 0.7) * cell - PAD),
          width: px(size),
          height: px(size * 1.42),
          '--r': `${Math.round(rand() * 360)}deg`,
          '--dr': `${sway.toFixed(1)}deg`,
          '--dx': px(Math.cos(angle) * drift),
          '--dy': px(Math.sin(angle) * drift),
          '--ox': `${Math.round(30 + rand() * 40)}%`,
          '--oy': `${Math.round(20 + rand() * 60)}%`,
          '--t1': `${driftTime.toFixed(1)}s`,
          '--t2': `${swayTime.toFixed(1)}s`,
          '--d1': `-${(rand() * driftTime).toFixed(1)}s`,
          '--d2': `-${(rand() * swayTime).toFixed(1)}s`,
          '--in': `${(rand() * 0.9).toFixed(2)}s`,
        },
      })
    }
  }
  return byDepth
}

let laidOutWidth = 0
function relayout() {
  // Only a new width redraws the field: phones change the height while scrolling (address bar).
  if (window.innerWidth === laidOutWidth) return
  laidOutWidth = window.innerWidth
  layers.value = layout(window.innerWidth, Math.max(window.innerHeight, window.screen?.height || 0))
}

let resizeTimer = 0
function onResize() {
  clearTimeout(resizeTimer)
  resizeTimer = setTimeout(relayout, 200)
}

// Parallax: the layers lean away from the mouse, near beans the most. A CSS transition smooths it.
const finePointer = window.matchMedia('(hover: hover) and (pointer: fine)')
const lessMotion = window.matchMedia('(prefers-reduced-motion: reduce)')
let frame = 0
let target = [0, 0]
function lean(x, y) {
  target = [x, y]
  if (frame) return
  frame = requestAnimationFrame(() => {
    frame = 0
    root.value?.style.setProperty('--px', target[0].toFixed(3))
    root.value?.style.setProperty('--py', target[1].toFixed(3))
  })
}
function onPointerMove(e) {
  if (!finePointer.matches || lessMotion.matches || e.pointerType !== 'mouse') return
  lean(-(e.clientX / window.innerWidth - 0.5) * 2, -(e.clientY / window.innerHeight - 0.5) * 2)
}
function onPointerOut(e) {
  if (!e.relatedTarget) lean(0, 0)
}

onMounted(() => {
  relayout()
  window.addEventListener('resize', onResize)
  window.addEventListener('pointermove', onPointerMove, { passive: true })
  document.addEventListener('pointerout', onPointerOut)
})

onUnmounted(() => {
  window.removeEventListener('resize', onResize)
  window.removeEventListener('pointermove', onPointerMove)
  document.removeEventListener('pointerout', onPointerOut)
  clearTimeout(resizeTimer)
  cancelAnimationFrame(frame)
})
</script>

<template>
  <div ref="root" class="bean-field" aria-hidden="true">
    <div v-for="layer in layers" :key="layer.name" class="bean-layer" :class="`bean-${layer.name}`">
      <span v-for="b in layer.beans" :key="b.k" class="bean" :style="b.style"></span>
    </div>
  </div>
</template>
