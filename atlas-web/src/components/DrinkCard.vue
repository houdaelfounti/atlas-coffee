<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { loc } from '../i18n'
import { money, optionsSummary } from '../format'
import { changedOptions, menuCache, orderLink } from '../menuCache'
import { artTemp } from '../menuModel'
import DrinkArt from './DrinkArt.vue'

// A drink shared in a space: the item and the options its author chose, as service-menu priced them.
// "Order this" opens the same drink with the same options in the menu, at today's price.
const props = defineProps({
  card: { type: Object, required: true },
  canOrder: { type: Boolean, default: true },
  removable: { type: Boolean, default: false },
})
defineEmits(['remove'])

const { t } = useI18n()

const drink = computed(() => menuCache.byId.get(props.card.drinkId) || null)
const selection = computed(() => Object.fromEntries((props.card.options || []).map((o) => [o.group, o.code])))
const label = computed(() => optionsSummary(changedOptions(drink.value, props.card.options || [])))
const onMenu = computed(() => !!drink.value && drink.value.onSale)
const link = computed(() => orderLink(props.card.drinkId, props.card.options || []))
</script>

<template>
  <div class="drink-card">
    <DrinkArt
      :art="drink?.image || ''"
      :temp="drink ? artTemp(drink, selection) : null"
      :options="selection"
      :size="52"
    />
    <div class="drink-card-text">
      <strong>{{ loc(card.name) }}</strong>
      <span class="muted small">{{ label || t('spaces.asItComes') }}</span>
      <span class="small drink-card-price">{{ money(card.unitPrice) }}</span>
    </div>
    <button v-if="removable" type="button" class="icon-btn" :aria-label="t('spaces.removeDrink')" @click="$emit('remove')">×</button>
    <template v-else-if="canOrder">
      <RouterLink v-if="onMenu" :to="link" class="btn btn-sm btn-ghost drink-card-order">{{ t('spaces.orderThis') }}</RouterLink>
      <span v-else class="muted small">{{ t('spaces.notOnMenu') }}</span>
    </template>
  </div>
</template>
