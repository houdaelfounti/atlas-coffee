<script setup>
import { computed, useId } from 'vue'

// Drawn product pictures, so the project needs no image files or licences. The menu's `image` field picks
// the colours; hot drinks get a paper cup with a sleeve, iced ones a clear cup, bakery its own shape.
const props = defineProps({
  art: { type: String, default: '' },
  temp: { type: String, default: null },
  size: { type: Number, default: 72 },
})

// bottom / top: the two layers seen through a clear cup; accent: sleeve and straw; slice: fruit garnish.
const PALETTE = {
  latte: { bg: '#f4e9de', bottom: '#ecdcc9', top: '#9a6643', accent: '#8b5a3c' },
  'flat-white': { bg: '#f4e9de', bottom: '#c99b70', top: '#f3e6d6', accent: '#a0704a' },
  americano: { bg: '#efe4da', bottom: '#3e2617', top: '#5c3a23', accent: '#3e2617' },
  cappuccino: { bg: '#f4e9de', bottom: '#b07d52', top: '#f7efe6', accent: '#a0704a' },
  mocha: { bg: '#efe1d6', bottom: '#6b3e2a', top: '#a2704f', accent: '#5b3524' },
  'cold-brew': { bg: '#e8e0d8', bottom: '#2c1a10', top: '#4b2f1e', accent: '#2c1a10' },
  caramel: { bg: '#f7ead9', bottom: '#ead0ad', top: '#c17f35', accent: '#c17f35' },
  coconut: { bg: '#eef4ee', bottom: '#f6efe4', top: '#9c6b47', accent: '#4f8a6b' },
  velvet: { bg: '#f6e7e1', bottom: '#dcb29a', top: '#8e4e33', accent: '#8e4e33' },
  'thick-milk': { bg: '#f5ece2', bottom: '#efe1cf', top: '#a06b45', accent: '#a06b45' },
  'coconut-cloud': { bg: '#eaf1f4', bottom: '#9b6b48', top: '#ffffff', accent: '#5a8fa8' },
  orange: { bg: '#fdeedc', bottom: '#f6a33b', top: '#4a2e1d', accent: '#e07b12', slice: ['#f8b24e', '#e07b12'] },
  grapefruit: { bg: '#fde5e6', bottom: '#ee6f73', top: '#4a2e1d', accent: '#d94a52', slice: ['#f58d92', '#d94a52'] },
  lemon: { bg: '#fbf6da', bottom: '#3a2416', top: '#5a3a23', accent: '#e2bd1f', slice: ['#f6e27a', '#e2bd1f'] },
  matcha: { bg: '#eaf1e1', bottom: '#edf1e0', top: '#7ea34e', accent: '#6b8f3e' },
  jasmine: { bg: '#f5f1e3', bottom: '#ece2c6', top: '#b79a5b', accent: '#9c8146' },
  'earl-grey': { bg: '#f2e9e0', bottom: '#c9a27f', top: '#8d6544', accent: '#6e4c33' },
  'matcha-coconut': { bg: '#e9f2e2', bottom: '#f5efe4', top: '#86ae5a', accent: '#6b8f3e' },
  chocolate: { bg: '#f0e2da', bottom: '#5a3022', top: '#8c5a43', accent: '#5a3022' },
  strawberry: { bg: '#fce9ed', bottom: '#f7c4cf', top: '#e5677f', accent: '#d9506b' },
  lemonade: { bg: '#fbf7dd', bottom: '#f6e58d', top: '#fff9da', accent: '#7bb661', slice: ['#f6e27a', '#e2bd1f'] },
  gingerbread: { bg: '#f6e6d6', bottom: '#d9b48c', top: '#8a4f2a', accent: '#b3362b' },
  peppermint: { bg: '#fbe9ea', bottom: '#5a3022', top: '#f4f1ee', accent: '#c0392b', stripes: true },
  chestnut: { bg: '#f3e8dc', bottom: '#c9a07a', top: '#7a4a2c', accent: '#2f6b46' },
  croissant: { bg: '#faebd3' },
  muffin: { bg: '#f1e3da' },
  sandwich: { bg: '#f8eedc' },
  cheesecake: { bg: '#fbf1de' },
  stollen: { bg: '#eef3ec' },
}

const BAKERY = ['croissant', 'muffin', 'sandwich', 'cheesecake', 'stollen']

// Each picture clips to its own cup outline, so the clipPath id must be unique on the page.
const clipId = `cup-${useId()}`

const p = computed(() => PALETTE[props.art] || PALETTE.latte)
const kind = computed(() => {
  if (BAKERY.includes(props.art)) return props.art
  return props.temp === 'HOT' ? 'hot' : 'iced'
})
</script>

<template>
  <svg class="drink-art" :width="size" :height="size" viewBox="0 0 80 80" aria-hidden="true" focusable="false">
    <circle cx="40" cy="40" r="38" :fill="p.bg" />

    <!-- Iced: clear cup showing two layers, ice cubes, a straw -->
    <g v-if="kind === 'iced'">
      <defs>
        <clipPath :id="clipId"><path d="M25 22 H55 L51.5 70 H28.5 Z" /></clipPath>
      </defs>
      <g :clip-path="`url(#${clipId})`">
        <rect x="20" y="30" width="40" height="42" :fill="p.bottom" />
        <rect x="20" y="30" width="40" height="11" :fill="p.top" />
        <rect x="30" y="34" width="8" height="8" rx="2" fill="#fff" opacity=".55" transform="rotate(-12 34 38)" />
        <rect x="41" y="37" width="8" height="8" rx="2" fill="#fff" opacity=".5" transform="rotate(10 45 41)" />
        <g v-if="p.slice">
          <circle cx="35" cy="56" r="7" :fill="p.slice[0]" :stroke="p.slice[1]" stroke-width="1.5" />
          <path d="M35 49.5 V62.5 M28.5 56 H41.5 M30.4 51.4 L39.6 60.6 M39.6 51.4 L30.4 60.6" :stroke="p.slice[1]" stroke-width=".8" opacity=".7" />
        </g>
      </g>
      <path d="M25 22 H55 L51.5 70 H28.5 Z" fill="#fff" fill-opacity=".16" stroke="#2b211b" stroke-opacity=".2" stroke-width="1.5" stroke-linejoin="round" />
      <rect x="22.5" y="19" width="35" height="4" rx="2" fill="#fff" stroke="#2b211b" stroke-opacity=".15" />
      <path d="M47 6 L43 48" :stroke="p.accent" stroke-width="3.5" stroke-linecap="round" />
    </g>

    <!-- Hot: paper cup with lid, sleeve and steam -->
    <g v-else-if="kind === 'hot'">
      <path d="M35 14 q-3 -4 0 -8 M45 14 q-3 -4 0 -8" stroke="#b9aca3" stroke-width="2" fill="none" stroke-linecap="round" />
      <path d="M26 26 H54 L51 70 H29 Z" fill="#fffdf9" stroke="#2b211b" stroke-opacity=".15" stroke-width="1.5" stroke-linejoin="round" />
      <path d="M26.9 40 H53.1 L52 56 H28 Z" :fill="p.accent" />
      <!-- Seasonal sleeve: candy stripes (peppermint) -->
      <path v-if="p.stripes" d="M31 40 L35 40 L30 56 L28 56 Z M39 40 L43 40 L38 56 L34 56 Z M47 40 L51 40 L46 56 L42 56 Z" fill="#fff" opacity=".75" />
      <circle cx="40" cy="48" r="3.2" fill="#fff" opacity=".9" />
      <rect x="23.5" y="21" width="33" height="6" rx="3" fill="#f3eee8" stroke="#2b211b" stroke-opacity=".15" />
      <rect x="29" y="17" width="22" height="5" rx="2.5" fill="#e9e1d8" />
    </g>

    <g v-else-if="kind === 'croissant'" stroke="#b86e25" stroke-width="1.2">
      <ellipse cx="19" cy="52" rx="5" ry="7.5" transform="rotate(-55 19 52)" fill="#d98f3b" />
      <ellipse cx="61" cy="52" rx="5" ry="7.5" transform="rotate(55 61 52)" fill="#d98f3b" />
      <ellipse cx="28" cy="47" rx="8" ry="11" transform="rotate(-35 28 47)" fill="#e6a24c" />
      <ellipse cx="52" cy="47" rx="8" ry="11" transform="rotate(35 52 47)" fill="#e6a24c" />
      <ellipse cx="40" cy="44" rx="10" ry="14" fill="#efb75f" />
    </g>

    <g v-else-if="kind === 'muffin'">
      <ellipse cx="40" cy="43" rx="19" ry="13" fill="#6b3e2a" />
      <circle cx="33" cy="39" r="1.8" fill="#3b2116" />
      <circle cx="44" cy="36" r="1.8" fill="#3b2116" />
      <circle cx="48" cy="44" r="1.8" fill="#3b2116" />
      <circle cx="37" cy="46" r="1.8" fill="#3b2116" />
      <path d="M22 46 H58 L53 68 H27 Z" fill="#c47a45" />
      <path d="M31 46 L32.5 68 M40 46 V68 M49 46 L47.5 68" stroke="#a5602f" stroke-width="1.2" />
    </g>

    <g v-else-if="kind === 'sandwich'">
      <path d="M16 62 L40 20 L64 62 Z" fill="#d9a35b" />
      <path d="M22 59 L40 27 L58 59 Z" fill="#f7e3b5" />
      <path d="M17 66 H63 L61 61 H19 Z" fill="#7bb661" />
      <path d="M18 69 H62 L61 65 H19 Z" fill="#e98c8c" />
      <path d="M17 72 H63 L62 68.5 H18 Z" fill="#f2c14e" />
    </g>

    <!-- Stollen: a dusted loaf, sliced to show fruit and marzipan -->
    <g v-else-if="kind === 'stollen'">
      <path d="M14 52 Q16 34 40 32 Q64 34 66 52 Q64 62 40 63 Q16 62 14 52 Z" fill="#d9a35b" />
      <path d="M17 49 Q20 37 40 35.5 Q60 37 63 49 Q52 44 40 44 Q28 44 17 49 Z" fill="#fbf7f0" />
      <ellipse cx="57" cy="54" rx="7" ry="7.5" fill="#f3dcae" stroke="#c98d43" stroke-width="1.2" />
      <circle cx="57" cy="54" r="2.6" fill="#f7e9a0" />
      <circle cx="53.5" cy="51" r="1.1" fill="#b3362b" />
      <circle cx="60" cy="58" r="1.1" fill="#2f6b46" />
      <circle cx="54" cy="58" r="1" fill="#6b3e2a" />
      <circle cx="28" cy="40" r=".9" fill="#fff" />
      <circle cx="36" cy="38.5" r=".9" fill="#fff" />
      <circle cx="47" cy="39" r=".9" fill="#fff" />
    </g>

    <g v-else-if="kind === 'cheesecake'">
      <path d="M16 44 L58 30 L64 42 Z" fill="#fbe7b5" />
      <path d="M16 44 L64 42 V58 L16 60 Z" fill="#f3d38a" />
      <path d="M16 60 L64 58 V64 L16 66 Z" fill="#c68b4e" />
      <circle cx="52" cy="33" r="5" fill="#e5677f" />
      <path d="M50 28.5 q2 -3 4 0" stroke="#5c9a45" stroke-width="1.6" fill="none" stroke-linecap="round" />
    </g>
  </svg>
</template>
