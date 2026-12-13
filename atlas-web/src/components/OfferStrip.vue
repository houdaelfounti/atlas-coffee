<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { loc } from '../i18n'
import { artTemp, defaultSelection } from '../menuModel'
import DrinkArt from './DrinkArt.vue'

// The offers above the menu: what each combo or gift needs, what it gives, when it applies, and an
// "Add the set" button that puts a ready-made set in the cart. The order service applies the offers
// itself (best combination for the customer), so a customer who builds the set by hand gets it too.
const props = defineProps({
  offers: { type: Array, required: true },
  drinks: { type: Array, required: true },
  disabled: { type: Boolean, default: false },
})
defineEmits(['add'])

const { t } = useI18n()

const byId = computed(() => new Map(props.drinks.map((d) => [d.id, d])))

/** The suggested items that are on today's menu, with their options, for the little pictures. */
function pictures(offer) {
  const result = []
  for (const pick of offer.suggestion) {
    const drink = byId.value.get(pick.drinkId)
    if (!drink) continue
    const selection = { ...defaultSelection(drink), ...pick.options }
    for (let n = 0; n < Math.min(pick.quantity, 2) && result.length < 4; n++) {
      result.push({ key: `${pick.drinkId}-${n}`, drink, selection })
    }
  }
  return result
}

function hours(offer) {
  if (offer.fromHour === 0 && offer.toHour === 24) return ''
  return offer.toHour === 24
    ? t('offers.fromHour', { from: offer.fromHour })
    : t('offers.hours', { from: offer.fromHour, to: offer.toHour })
}
</script>

<template>
  <section v-if="offers.length" class="offers" aria-labelledby="offers-title">
    <div class="offers-head">
      <h2 id="offers-title">{{ t('offers.title') }}</h2>
      <p class="muted small">{{ t('offers.auto') }}</p>
    </div>
    <div class="offer-row">
      <article
        v-for="(o, i) in offers"
        :key="o.code"
        class="card offer"
        :class="[`offer-${o.code.toLowerCase().replaceAll('_', '-')}`, { later: !o.availableNow }]"
        :style="{ '--i': i }"
      >
        <div class="offer-art" aria-hidden="true">
          <DrinkArt
            v-for="p in pictures(o)"
            :key="p.key"
            :art="p.drink.image"
            :temp="artTemp(p.drink, p.selection)"
            :options="p.selection"
            :size="40"
          />
        </div>
        <div class="offer-title">
          <h3>{{ loc(o.name) }}</h3>
          <span class="offer-badge">{{ loc(o.benefit) }}</span>
        </div>
        <p class="offer-desc">{{ loc(o.description) }}</p>
        <div class="offer-foot">
          <p class="offer-meta small">
            <span v-if="hours(o)">{{ hours(o) }}</span>
            <span v-if="o.membersOnly">{{ t('offers.members') }}</span>
            <span v-if="o.maxPerOrder > 1">{{ t('offers.upTo', { n: o.maxPerOrder }) }}</span>
          </p>
          <button
            type="button"
            class="btn btn-sm offer-add"
            :class="o.availableNow ? 'btn-primary' : 'btn-ghost'"
            :disabled="disabled || !o.availableNow || !o.suggestion.length"
            @click="$emit('add', o)"
          >
            {{ o.availableNow ? t('offers.addSet') : t('offers.notNow') }}
          </button>
        </div>
      </article>
    </div>
  </section>
</template>
