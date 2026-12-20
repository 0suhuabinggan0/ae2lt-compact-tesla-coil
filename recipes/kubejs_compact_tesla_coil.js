// Place this file in the pack's kubejs/server_scripts/ folder.
// Optional: the mod JAR already includes this overload processing factory recipe.
ServerEvents.recipes(event => {
  event.custom({
    type: 'ae2lt:overload_processing',
    priority: 0,
    inputs: [
      { ingredient: { item: 'ae2lt:tesla_coil' }, count: 64 },
      { ingredient: { item: 'ae2lt:ultimate_overload_core' }, count: 4 },
      { ingredient: { item: 'ae2lt:overload_processor' }, count: 16 },
      { ingredient: { item: 'ae2:crystal_resonance_generator' }, count: 16 }
    ],
    results: [
      { id: 'ae2lt_compact:compact_tesla_coil', count: 1 }
    ],
    totalEnergy: 50000000,
    lightningCost: 128,
    lightningTier: 'extreme_high_voltage'
  }).id('ae2lt_compact:compact_tesla_coil')

  event.shapeless('ae2lt_compact:direct_ehv_upgrade', [
    'ae2:advanced_card',
    'ae2lt:overload_processor',
    'ae2lt:overload_processor',
    'ae2lt:ultimate_overload_core',
    'ae2:crystal_resonance_generator',
    'ae2:crystal_resonance_generator'
  ]).id('ae2lt_compact:direct_ehv_upgrade')

  event.shapeless('ae2lt_compact:overload_crystal_upgrade', [
    'ae2:advanced_card',
    'ae2lt:overload_processor',
    'ae2lt:overload_processor',
    'ae2lt:ultimate_overload_core',
    'ae2:crystal_resonance_generator',
    'ae2:crystal_resonance_generator',
    'ae2lt:overload_crystal',
    'ae2lt:overload_crystal',
    'ae2lt:overload_crystal'
  ]).id('ae2lt_compact:overload_crystal_upgrade')
})
