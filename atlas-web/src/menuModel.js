// Pricing and option helpers for the menu page. The server prices every order again (BR-04);
// these only show the customer the same number before they order.

/** { SIZE: { code, name, values, byValue: { M: {...}, L: {...} } }, ... } */
export function indexGroups(optionGroups = []) {
  const groups = {}
  for (const g of optionGroups) {
    groups[g.code] = { ...g, byValue: Object.fromEntries(g.values.map((v) => [v.code, v])) }
  }
  return groups
}

/** The drink's default value for every group it offers. */
export function defaultSelection(drink) {
  return Object.fromEntries(drink.options.map((o) => [o.group, o.defaultValue]))
}

/** The chosen values with their names and surcharges, in the drink's group order. */
export function chosenOptions(drink, selection, groups) {
  return drink.options.map((o) => {
    const code = selection[o.group] ?? o.defaultValue
    const value = groups[o.group]?.byValue[code]
    return { group: o.group, code, name: value?.name, priceDelta: Number(value?.priceDelta ?? 0) }
  })
}

export function unitPrice(drink, selection, groups) {
  return chosenOptions(drink, selection, groups).reduce((sum, o) => sum + o.priceDelta, Number(drink.price))
}

/** True when some option costs extra, so the card shows "from ¥28". */
export function hasSurcharges(drink, groups) {
  return drink.options.some((o) => o.values.some((code) => Number(groups[o.group]?.byValue[code]?.priceDelta) > 0))
}

/** Hot drinks are drawn in a paper cup, the rest in a clear one; bakery has no temperature. */
export function artTemp(drink, selection) {
  if (!drink.options.some((o) => o.group === 'TEMP')) return null
  return selection?.TEMP ?? drink.options.find((o) => o.group === 'TEMP').defaultValue
}

/** Cart lines with the same item and the same options are one line. */
export function lineKey(drinkId, selection) {
  const parts = Object.keys(selection)
    .sort()
    .map((group) => `${group}=${selection[group]}`)
  return `${drinkId}|${parts.join(',')}`
}
