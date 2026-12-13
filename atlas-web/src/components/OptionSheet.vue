<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { loc, locOther } from '../i18n'
import { money, optionsSummary, surcharge } from '../format'
import { artTemp, chosenOptions, defaultSelection, unitPrice } from '../menuModel'
import DrinkArt from './DrinkArt.vue'

// Customisation sheet: one chip row per option group the drink offers, a quantity and the live price.
// A centred dialog on wide screens, a bottom sheet on phones.
const props = defineProps({
  drink: { type: Object, required: true },
  groups: { type: Object, required: true },
  maxQuantity: { type: Number, default: 10 },
  // Choices to start from (e.g. the customer's usual, suggested by the assistant); invalid ones are ignored.
  initial: { type: Object, default: null },
})
const emit = defineEmits(['add', 'close'])
const { t } = useI18n()

const titleId = useId()
const dialog = ref(null)
function startSelection() {
  const selection = defaultSelection(props.drink)
  for (const o of props.drink.options) {
    const code = props.initial?.[o.group]
    if (code && o.values.includes(code)) selection[o.group] = code
  }
  return selection
}

const selection = reactive(startSelection())
const quantity = ref(1)

const chosen = computed(() => chosenOptions(props.drink, selection, props.groups))
const price = computed(() => unitPrice(props.drink, selection, props.groups))
const total = computed(() => price.value * quantity.value)

function value(group, code) {
  return props.groups[group]?.byValue[code]
}

function add() {
  emit('add', { selection: { ...selection }, chosen: chosen.value, unitPrice: price.value, quantity: quantity.value })
}

let previousOverflow = ''
onMounted(() => {
  previousOverflow = document.body.style.overflow
  document.body.style.overflow = 'hidden'
  dialog.value?.focus()
})
onBeforeUnmount(() => {
  document.body.style.overflow = previousOverflow
})
</script>

<template>
  <Teleport to="body">
    <div class="sheet-backdrop" @click.self="emit('close')">
      <div
        ref="dialog"
        class="sheet"
        role="dialog"
        aria-modal="true"
        :aria-labelledby="titleId"
        tabindex="-1"
        @keydown.esc="emit('close')"
      >
        <button type="button" class="sheet-close" :aria-label="t('sheet.close')" @click="emit('close')">×</button>

        <header class="sheet-head">
          <DrinkArt :art="drink.image" :temp="artTemp(drink, selection)" :options="selection" :size="112" />
          <div>
            <h2 :id="titleId">{{ loc(drink.name) }}</h2>
            <p v-if="locOther(drink.name)" class="alt-name">{{ locOther(drink.name) }}</p>
            <p class="muted small">{{ loc(drink.description) }}</p>
          </div>
        </header>

        <div class="sheet-body">
          <fieldset v-for="o in drink.options" :key="o.group" class="option-group">
            <legend>{{ loc(groups[o.group]?.name) }}</legend>
            <div class="option-chips">
              <button
                v-for="code in o.values"
                :key="code"
                type="button"
                class="option-chip"
                :class="{ active: selection[o.group] === code }"
                :aria-pressed="selection[o.group] === code"
                @click="selection[o.group] = code"
              >
                {{ loc(value(o.group, code)?.name) }}
                <small v-if="surcharge(value(o.group, code)?.priceDelta)">{{ surcharge(value(o.group, code)?.priceDelta) }}</small>
              </button>
            </div>
          </fieldset>
        </div>

        <footer class="sheet-foot">
          <div class="sheet-summary">
            <strong :key="total" class="sheet-price bump">{{ money(total) }}</strong>
            <span class="muted small">{{ optionsSummary(chosen) }}</span>
          </div>
          <div class="stepper" role="group" :aria-label="t('sheet.quantity')">
            <button type="button" :aria-label="'−1'" :disabled="quantity <= 1" @click="quantity--">−</button>
            <span>{{ quantity }}</span>
            <button type="button" :aria-label="'+1'" :disabled="quantity >= maxQuantity" @click="quantity++">+</button>
          </div>
          <button type="button" class="btn btn-primary sheet-add" @click="add">
            {{ t('sheet.addToOrder', { price: money(total) }) }}
          </button>
        </footer>
      </div>
    </div>
  </Teleport>
</template>
