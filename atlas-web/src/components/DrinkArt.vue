<script setup>
import { computed, useId } from 'vue'

// Drawn product pictures, so the project needs no image files or licences. The menu's `image` field picks
// the colours; hot drinks get a paper cup with a sleeve, iced ones a clear cup, bakery its own shape.
// Given the customer's choices (`options`), the picture follows them: a bigger cup for Large and Extra
// large, whipped cream under a dome lid, a cheese-foam cap, a dusting, warm pastry.
const props = defineProps({
  art: { type: String, default: '' },
  temp: { type: String, default: null },
  size: { type: Number, default: 72 },
  options: { type: Object, default: null },
})

// bottom / top: the two layers seen through a clear cup; accent: sleeve and straw; slice: fruit garnish;
// streaks: syrup running down the inside of the cup; flecks: petals or bits; stripes: candy-cane sleeve.
const PALETTE = {
  latte: { bg: '#f4e9de', bottom: '#ecdcc9', top: '#9a6643', accent: '#8b5a3c' },
  'flat-white': { bg: '#f4e9de', bottom: '#c99b70', top: '#f3e6d6', accent: '#a0704a' },
  americano: { bg: '#efe4da', bottom: '#3e2617', top: '#5c3a23', accent: '#3e2617' },
  cappuccino: { bg: '#f4e9de', bottom: '#b07d52', top: '#f7efe6', accent: '#a0704a' },
  mocha: { bg: '#efe1d6', bottom: '#6b3e2a', top: '#a2704f', accent: '#5b3524' },
  'cold-brew': { bg: '#e8e0d8', bottom: '#2c1a10', top: '#4b2f1e', accent: '#2c1a10' },
  caramel: { bg: '#f7ead9', bottom: '#ead0ad', top: '#c17f35', accent: '#c17f35' },
  cortado: { bg: '#f3e7dc', bottom: '#b9875d', top: '#efe0cf', accent: '#7a4e31' },
  spanish: { bg: '#f6ead9', bottom: '#efdcbf', top: '#a8683c', accent: '#b07a3e', streaks: '#f7efe0' },
  dirty: { bg: '#efe6dd', bottom: '#f7f1ea', top: '#3e2617', accent: '#3e2617' },
  coconut: { bg: '#eef4ee', bottom: '#f6efe4', top: '#9c6b47', accent: '#4f8a6b' },
  velvet: { bg: '#f6e7e1', bottom: '#dcb29a', top: '#8e4e33', accent: '#8e4e33' },
  'thick-milk': { bg: '#f5ece2', bottom: '#efe1cf', top: '#a06b45', accent: '#a06b45' },
  'coconut-cloud': { bg: '#eaf1f4', bottom: '#9b6b48', top: '#ffffff', accent: '#5a8fa8' },
  'brown-sugar': { bg: '#f4e6d8', bottom: '#ead7c0', top: '#8a5230', accent: '#5b2e12', streaks: '#6b3415' },
  osmanthus: { bg: '#fbf3dc', bottom: '#f3e5c4', top: '#b98a4a', accent: '#d39a1f', flecks: '#e8a91c' },
  rose: { bg: '#fbe8ec', bottom: '#f4d2da', top: '#a4553f', accent: '#c2566f', flecks: '#d96a86' },
  orange: { bg: '#fdeedc', bottom: '#f6a33b', top: '#4a2e1d', accent: '#e07b12', slice: ['#f8b24e', '#e07b12'] },
  grapefruit: { bg: '#fde5e6', bottom: '#ee6f73', top: '#4a2e1d', accent: '#d94a52', slice: ['#f58d92', '#d94a52'] },
  lemon: { bg: '#fbf6da', bottom: '#3a2416', top: '#5a3a23', accent: '#e2bd1f', slice: ['#f6e27a', '#e2bd1f'] },
  lychee: { bg: '#fbeef0', bottom: '#3a2416', top: '#5a3a23', accent: '#d8737f', slice: ['#fbf4ef', '#e3a3ab'] },
  peach: { bg: '#fdebe0', bottom: '#f7b994', top: '#4a2e1d', accent: '#ec8a63', slice: ['#fcd3b6', '#ec8a63'] },
  'coconut-water': { bg: '#eaf4ec', bottom: '#eef5ee', top: '#4a2e1d', accent: '#5c9a6e' },
  matcha: { bg: '#eaf1e1', bottom: '#edf1e0', top: '#7ea34e', accent: '#6b8f3e' },
  jasmine: { bg: '#f5f1e3', bottom: '#ece2c6', top: '#b79a5b', accent: '#9c8146' },
  'earl-grey': { bg: '#f2e9e0', bottom: '#c9a27f', top: '#8d6544', accent: '#6e4c33' },
  'matcha-coconut': { bg: '#e9f2e2', bottom: '#f5efe4', top: '#86ae5a', accent: '#6b8f3e' },
  hojicha: { bg: '#f1e6da', bottom: '#e3cdb2', top: '#8a5a3b', accent: '#7a4e31' },
  'peach-oolong': { bg: '#fdeee2', bottom: '#f4b98f', top: '#f9dcc4', accent: '#e58a62', slice: ['#fcd3b6', '#ec8a63'] },
  taro: { bg: '#f1e9f6', bottom: '#e5d6ef', top: '#a582c4', accent: '#8a63ad', flecks: '#b79ad2' },
  chocolate: { bg: '#f0e2da', bottom: '#5a3022', top: '#8c5a43', accent: '#5a3022' },
  strawberry: { bg: '#fce9ed', bottom: '#f7c4cf', top: '#e5677f', accent: '#d9506b' },
  lemonade: { bg: '#fbf7dd', bottom: '#f6e58d', top: '#fff9da', accent: '#7bb661', slice: ['#f6e27a', '#e2bd1f'] },
  mango: { bg: '#fff4da', bottom: '#ffc845', top: '#ffe08a', accent: '#f29f05' },
  blueberry: { bg: '#eeeef8', bottom: '#f6f4fb', top: '#6064ad', accent: '#5b5ea6', flecks: '#4a4d96' },
  gingerbread: { bg: '#f6e6d6', bottom: '#d9b48c', top: '#8a4f2a', accent: '#b3362b' },
  peppermint: { bg: '#fbe9ea', bottom: '#5a3022', top: '#f4f1ee', accent: '#c0392b', stripes: true },
  chestnut: { bg: '#f3e8dc', bottom: '#c9a07a', top: '#7a4a2c', accent: '#2f6b46' },
  // Little ones: small mugs (top: the drink's surface, accent: the mug) and a kid-sized juice cup.
  babyccino: { bg: '#fdf0e6', top: '#fffaf2', accent: '#7fb3d5' },
  'kids-chocolate': { bg: '#f6e6dc', top: '#8c5a43', accent: '#e98c8c' },
  steamer: { bg: '#fbf3e3', top: '#fdf6ea', accent: '#f2c14e', flecks: '#b98a4a' },
  'apple-juice': { bg: '#f1f7e2', bottom: '#f2c94c', top: '#f7dc7b', accent: '#7bb661', slice: ['#eef6cf', '#9cc35a'] },
  affogato: { bg: '#f4ebe1' },
  croissant: { bg: '#faebd3' },
  muffin: { bg: '#f1e3da' },
  sandwich: { bg: '#f8eedc' },
  cheesecake: { bg: '#fbf1de' },
  tiramisu: { bg: '#f3e9df' },
  cookie: { bg: '#f6ebdd' },
  bagel: { bg: '#f8eedc' },
  'egg-tart': { bg: '#fdf1d8' },
  stollen: { bg: '#eef3ec' },
}

// Items drawn as their own shape instead of a cup.
const SHAPES = ['affogato', 'croissant', 'muffin', 'sandwich', 'cheesecake', 'tiramisu', 'cookie', 'bagel', 'egg-tart', 'stollen']
// Kids' warm drinks come in a small mug; the juice in a smaller clear cup.
const MUGS = ['babyccino', 'kids-chocolate', 'steamer']
const KID_CUPS = ['apple-juice']
const CUP_SCALE = { M: 1, L: 1.06, XL: 1.12 }
const DUST = { COCOA: '#5b3524', CINNAMON: '#a0582a' }

// Each picture clips to its own cup outline, so the clipPath id must be unique on the page.
const clipId = `cup-${useId()}`

const p = computed(() => PALETTE[props.art] || PALETTE.latte)
const kind = computed(() => {
  if (SHAPES.includes(props.art)) return props.art
  if (MUGS.includes(props.art)) return 'mug'
  return props.temp === 'HOT' ? 'hot' : 'iced'
})
const topping = computed(() => props.options?.TOPPING)
const dust = computed(() => DUST[topping.value])
const warm = computed(() => props.options?.HEAT === 'WARM')
const cupStyle = computed(() => {
  const base = KID_CUPS.includes(props.art) ? 0.86 : 1
  return { transform: `scale(${base * (CUP_SCALE[props.options?.SIZE] || 1)})` }
})
</script>

<template>
  <svg class="drink-art" :class="`art-${kind}`" :width="size" :height="size" viewBox="0 0 80 80" aria-hidden="true" focusable="false">
    <circle cx="40" cy="40" r="38" :fill="p.bg" />

    <!-- Iced: clear cup showing two layers, ice cubes, a straw -->
    <g v-if="kind === 'iced'" class="cup" :style="cupStyle">
      <defs>
        <clipPath :id="clipId"><path d="M25 22 H55 L51.5 70 H28.5 Z" /></clipPath>
      </defs>
      <g :clip-path="`url(#${clipId})`">
        <rect x="20" y="30" width="40" height="42" :fill="p.bottom" />
        <rect x="20" y="30" width="40" height="11" :fill="p.top" />
        <path v-if="p.streaks" d="M27 40 q5 7 2 16 M37 40 q4 9 0 20 M47 40 q-3 8 1 15" :stroke="p.streaks" stroke-width="2.6" fill="none" stroke-linecap="round" opacity=".8" />
        <g v-if="p.flecks" :fill="p.flecks">
          <circle cx="31" cy="50" r="1.3" /><circle cx="45" cy="56" r="1.2" /><circle cx="38" cy="63" r="1.3" />
          <circle cx="48" cy="47" r="1.1" /><circle cx="32" cy="60" r="1" /><circle cx="41" cy="45" r="1" />
        </g>
        <g class="ice">
          <rect x="30" y="34" width="8" height="8" rx="2" fill="#fff" opacity=".55" transform="rotate(-12 34 38)" />
          <rect x="41" y="37" width="8" height="8" rx="2" fill="#fff" opacity=".5" transform="rotate(10 45 41)" />
        </g>
        <g v-if="p.slice">
          <circle cx="35" cy="56" r="7" :fill="p.slice[0]" :stroke="p.slice[1]" stroke-width="1.5" />
          <path d="M35 49.5 V62.5 M28.5 56 H41.5 M30.4 51.4 L39.6 60.6 M39.6 51.4 L30.4 60.6" :stroke="p.slice[1]" stroke-width=".8" opacity=".7" />
        </g>
        <path v-if="topping === 'CHEESE_FOAM'" class="pop-in" d="M20 24 H60 V33 Q55 36.5 50 33 Q45 29.5 40 33 Q35 36.5 30 33 Q25 29.5 20 33 Z" fill="#fff4d6" />
        <g v-if="dust" class="pop-in" :fill="dust">
          <circle cx="30" cy="31.5" r=".9" /><circle cx="36" cy="30.8" r=".8" /><circle cx="42" cy="31.6" r=".9" />
          <circle cx="48" cy="30.9" r=".8" /><circle cx="33" cy="33" r=".7" /><circle cx="45" cy="33" r=".7" />
        </g>
      </g>
      <path d="M25 22 H55 L51.5 70 H28.5 Z" fill="#fff" fill-opacity=".16" stroke="#2b211b" stroke-opacity=".2" stroke-width="1.5" stroke-linejoin="round" />
      <template v-if="topping === 'CREAM'">
        <path class="pop-in" d="M28 22 Q29 15 34 14 Q35 8.5 40 8.5 Q45 8.5 46 14 Q51 15 52 22 Z" fill="#fffaf2" stroke="#e9dccb" stroke-width="1" />
        <path d="M24 22.5 Q40 1 56 22.5" fill="none" stroke="#2b211b" stroke-opacity=".18" stroke-width="1.3" />
      </template>
      <rect x="22.5" y="19" width="35" height="4" rx="2" fill="#fff" stroke="#2b211b" stroke-opacity=".15" />
      <path d="M47 6 L43 48" :stroke="p.accent" stroke-width="3.5" stroke-linecap="round" />
    </g>

    <!-- Hot: paper cup with lid, sleeve and steam -->
    <g v-else-if="kind === 'hot'" class="cup" :style="cupStyle">
      <g class="steam">
        <path d="M35 14 q-3 -4 0 -8" stroke="#b9aca3" stroke-width="2" fill="none" stroke-linecap="round" />
        <path d="M45 14 q-3 -4 0 -8" stroke="#b9aca3" stroke-width="2" fill="none" stroke-linecap="round" />
      </g>
      <path d="M26 26 H54 L51 70 H29 Z" fill="#fffdf9" stroke="#2b211b" stroke-opacity=".15" stroke-width="1.5" stroke-linejoin="round" />
      <path d="M26.9 40 H53.1 L52 56 H28 Z" :fill="p.accent" />
      <!-- Seasonal sleeve: candy stripes (peppermint) -->
      <path v-if="p.stripes" d="M31 40 L35 40 L30 56 L28 56 Z M39 40 L43 40 L38 56 L34 56 Z M47 40 L51 40 L46 56 L42 56 Z" fill="#fff" opacity=".75" />
      <circle cx="40" cy="48" r="3.2" fill="#fff" opacity=".9" />
      <template v-if="topping === 'CREAM'">
        <!-- Whipped cream under a clear dome lid instead of the flat one -->
        <path class="pop-in" d="M28 26 Q29 18 34 17 Q35 11.5 40 11.5 Q45 11.5 46 17 Q51 18 52 26 Z" fill="#fffaf2" stroke="#e9dccb" stroke-width="1" />
        <path d="M24.5 26.5 Q40 4 55.5 26.5" fill="none" stroke="#2b211b" stroke-opacity=".18" stroke-width="1.3" />
        <rect x="23.5" y="24.5" width="33" height="3.5" rx="1.75" fill="#f3eee8" stroke="#2b211b" stroke-opacity=".15" />
      </template>
      <template v-else>
        <rect x="23.5" y="21" width="33" height="6" rx="3" fill="#f3eee8" stroke="#2b211b" stroke-opacity=".15" />
        <rect x="29" y="17" width="22" height="5" rx="2.5" fill="#e9e1d8" />
      </template>
    </g>

    <!-- Kids' mug: short and round with a handle and a heart, the drink seen from above, warm not hot -->
    <g v-else-if="kind === 'mug'" class="cup">
      <g class="steam">
        <path d="M34 22 q-3 -4 0 -8" stroke="#c9b9ad" stroke-width="2" fill="none" stroke-linecap="round" />
        <path d="M44 22 q-3 -4 0 -8" stroke="#c9b9ad" stroke-width="2" fill="none" stroke-linecap="round" />
      </g>
      <path d="M55 41 q10 0 10 8.5 q0 8.5 -10 8.5" fill="none" :stroke="p.accent" stroke-width="5" stroke-linecap="round" />
      <path d="M21 34 H57 V57 Q57 66 48 66 H30 Q21 66 21 57 Z" :fill="p.accent" />
      <path d="M21 34 H57 V57 Q57 66 48 66 H30 Q21 66 21 57 Z" fill="none" stroke="#2b211b" stroke-opacity=".12" stroke-width="1.2" />
      <path d="M39 55 l-5 -5 a3 3 0 0 1 5 -3.8 a3 3 0 0 1 5 3.8 z" fill="#fff" opacity=".85" />
      <ellipse cx="39" cy="34" rx="18" ry="4.8" fill="#fff" stroke="#2b211b" stroke-opacity=".12" />
      <ellipse cx="39" cy="34.3" rx="15.5" ry="3.6" :fill="p.top" />
      <g v-if="p.flecks" :fill="p.flecks">
        <circle cx="33" cy="34" r=".7" /><circle cx="40" cy="33.2" r=".6" /><circle cx="45" cy="34.8" r=".7" />
      </g>
      <g v-if="dust" class="pop-in" :fill="dust">
        <circle cx="31" cy="34" r=".9" /><circle cx="36" cy="33" r=".8" /><circle cx="41" cy="34.6" r=".9" />
        <circle cx="46" cy="33.4" r=".8" /><circle cx="38" cy="35.6" r=".7" /><circle cx="44" cy="35.8" r=".6" />
      </g>
      <path v-if="topping === 'CREAM'" class="pop-in" d="M25 34 Q26 26 31 25 Q32 19.5 39 19.5 Q46 19.5 47 25 Q52 26 53 34 Z" fill="#fffaf2" stroke="#e9dccb" stroke-width="1" />
    </g>

    <!-- Affogato: a glass with a scoop of ice cream under a pour of espresso -->
    <g v-else-if="kind === 'affogato'">
      <path d="M18 38 H62 Q60 62 40 64 Q20 62 18 38 Z" fill="#fff" fill-opacity=".55" stroke="#2b211b" stroke-opacity=".2" stroke-width="1.3" />
      <circle cx="40" cy="40" r="13" fill="#fbf3e4" />
      <circle cx="35" cy="36" r=".8" fill="#4b2f1e" /><circle cx="44" cy="38" r=".8" fill="#4b2f1e" /><circle cx="39" cy="44" r=".8" fill="#4b2f1e" />
      <path d="M27 43 Q33 47 40 45 Q47 47 53 43 Q53 57 40 59 Q27 57 27 43 Z" fill="#6b3e22" opacity=".92" />
      <path d="M46 31 Q49 38 46 45" stroke="#6b3e22" stroke-width="2.4" fill="none" stroke-linecap="round" />
      <g v-if="dust" class="pop-in" :fill="dust">
        <circle cx="34" cy="31" r=".9" /><circle cx="40" cy="29" r=".9" /><circle cx="37" cy="34" r=".8" /><circle cx="43" cy="32" r=".8" />
      </g>
      <rect x="33" y="64" width="14" height="4" rx="2" fill="#e9e1d8" />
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

    <g v-else-if="kind === 'cookie'">
      <circle cx="40" cy="44" r="22" fill="#c98d4b" />
      <circle cx="40" cy="44" r="19" fill="#dca865" />
      <rect x="30" y="35" width="5" height="4" rx="1.5" fill="#4a2a18" transform="rotate(-15 32 37)" />
      <rect x="44" y="33" width="5" height="4" rx="1.5" fill="#4a2a18" transform="rotate(20 46 35)" />
      <rect x="36" y="45" width="6" height="4.5" rx="1.5" fill="#4a2a18" />
      <rect x="49" y="47" width="4.5" height="4" rx="1.5" fill="#4a2a18" transform="rotate(-25 51 49)" />
      <rect x="28" y="50" width="4.5" height="4" rx="1.5" fill="#4a2a18" transform="rotate(10 30 52)" />
      <rect x="40" y="55" width="4" height="3.5" rx="1.2" fill="#4a2a18" />
    </g>

    <g v-else-if="kind === 'bagel'">
      <circle cx="40" cy="46" r="22" fill="#c98a45" />
      <circle cx="40" cy="46" r="19" fill="#d9a058" />
      <path d="M21 42 Q24 30 40 28.5 Q56 30 59 42 Q50 38 40 38.5 Q30 38 21 42 Z" fill="#fbf7ef" />
      <circle cx="40" cy="46" r="6.5" :fill="p.bg" />
      <g fill="#fdf3dc">
        <ellipse cx="27" cy="52" rx="1.3" ry=".7" transform="rotate(30 27 52)" />
        <ellipse cx="33" cy="60" rx="1.3" ry=".7" transform="rotate(-20 33 60)" />
        <ellipse cx="47" cy="60" rx="1.3" ry=".7" transform="rotate(15 47 60)" />
        <ellipse cx="54" cy="52" rx="1.3" ry=".7" transform="rotate(-35 54 52)" />
      </g>
    </g>

    <g v-else-if="kind === 'egg-tart'">
      <path d="M16 46 L22 63 H58 L64 46 Z" fill="#dba45a" />
      <path d="M22 50 V61 M30 50 V62 M40 50 V62 M50 50 V62 M58 50 V61" stroke="#c48a40" stroke-width="1" />
      <ellipse cx="40" cy="46" rx="24" ry="8" fill="#e8b86c" />
      <ellipse cx="40" cy="46" rx="19.5" ry="6" fill="#f7d46a" />
      <ellipse cx="35" cy="45" rx="4" ry="1.8" fill="#9b5a1f" opacity=".75" />
      <ellipse cx="46" cy="47" rx="3" ry="1.4" fill="#9b5a1f" opacity=".6" />
      <ellipse cx="42" cy="43.5" rx="2" ry="1" fill="#b56a24" opacity=".6" />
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

    <g v-else-if="kind === 'tiramisu'">
      <path d="M16 42 L58 30 L64 40 Z" fill="#6b3e22" />
      <path d="M16 42 L64 40 V46 L16 48 Z" fill="#a8703f" />
      <path d="M16 48 L64 46 V53 L16 55 Z" fill="#f7ecd6" />
      <path d="M16 55 L64 53 V59 L16 61 Z" fill="#a8703f" />
      <path d="M16 61 L64 59 V65 L16 67 Z" fill="#f7ecd6" />
      <circle cx="30" cy="37" r=".9" fill="#3b2116" /><circle cx="41" cy="35" r=".9" fill="#3b2116" /><circle cx="52" cy="35" r=".9" fill="#3b2116" />
    </g>

    <g v-else-if="kind === 'cheesecake'">
      <path d="M16 44 L58 30 L64 42 Z" fill="#fbe7b5" />
      <path d="M16 44 L64 42 V58 L16 60 Z" fill="#f3d38a" />
      <path d="M16 60 L64 58 V64 L16 66 Z" fill="#c68b4e" />
      <circle cx="52" cy="33" r="5" fill="#e5677f" />
      <path d="M50 28.5 q2 -3 4 0" stroke="#5c9a45" stroke-width="1.6" fill="none" stroke-linecap="round" />
    </g>

    <!-- Warmed pastry: a wisp of heat -->
    <g v-if="warm" class="steam pop-in">
      <path d="M33 22 q-3 -4 0 -8" stroke="#c9b9ad" stroke-width="2" fill="none" stroke-linecap="round" />
      <path d="M41 20 q-3 -4 0 -8" stroke="#c9b9ad" stroke-width="2" fill="none" stroke-linecap="round" />
      <path d="M49 22 q-3 -4 0 -8" stroke="#c9b9ad" stroke-width="2" fill="none" stroke-linecap="round" />
    </g>
  </svg>
</template>
