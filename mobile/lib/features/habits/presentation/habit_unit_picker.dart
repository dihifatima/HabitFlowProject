import 'package:flutter/material.dart';

import '../../../core/ui/habit_module_ui.dart';

enum HabitUnit {
  millilitres('mL', 'mL'),
  litres('L', 'L'),
  seconds('Secondes', 'secondes'),
  minutes('Minutes', 'minutes'),
  hours('Heures', 'heures'),
  metres('m', 'm'),
  kilometres('km', 'km'),
  steps('Pas', 'pas'),
  times('Fois', 'fois'),
  repetitions('Répétitions', 'répétitions'),
  pages('Pages', 'pages'),
  glasses('Verres', 'verres'),
  sessions('Séances', 'séances'),
  grams('g', 'g'),
  kilograms('kg', 'kg'),
  custom('Unité personnalisée', null);

  const HabitUnit(this.label, this.value);

  final String label;
  final String? value;
}

const _families = {
  'Volume': [HabitUnit.millilitres, HabitUnit.litres],
  'Durée': [HabitUnit.seconds, HabitUnit.minutes, HabitUnit.hours],
  'Distance et déplacement': [
    HabitUnit.metres,
    HabitUnit.kilometres,
    HabitUnit.steps,
  ],
  'Quantité': [
    HabitUnit.times,
    HabitUnit.repetitions,
    HabitUnit.pages,
    HabitUnit.glasses,
    HabitUnit.sessions,
  ],
  'Masse': [HabitUnit.grams, HabitUnit.kilograms],
};

class HabitUnitPicker extends StatelessWidget {
  const HabitUnitPicker({
    super.key,
    required this.value,
    required this.onChanged,
  });

  final HabitUnit? value;
  final ValueChanged<HabitUnit> onChanged;

  @override
  Widget build(BuildContext context) => FormField<HabitUnit>(
    initialValue: value,
    autovalidateMode: AutovalidateMode.onUserInteraction,
    validator: (value) => value == null ? 'Choisissez une unité.' : null,
    builder: (field) => ModulePickerButton(
      label: 'Unité',
      value: field.value?.value ?? field.value?.label ?? 'Choisir une unité',
      icon: Icons.straighten_outlined,
      errorText: field.errorText,
      onPressed: () async {
        FocusScope.of(field.context).unfocus();
        final unit = await showModuleDialog<HabitUnit>(
          field.context,
          (context) => _UnitDialog(selected: field.value),
        );
        if (!field.mounted || unit == null) return;
        field.didChange(unit);
        onChanged(unit);
      },
    ),
  );
}

class _UnitDialog extends StatelessWidget {
  const _UnitDialog({this.selected});

  final HabitUnit? selected;

  @override
  Widget build(BuildContext context) => AlertDialog(
    scrollable: true,
    title: const Text('Choisir une unité'),
    content: SizedBox(
      width: 420,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          for (final family in _families.entries) ...[
            Semantics(
              header: true,
              child: Text(
                family.key,
                style: Theme.of(context).textTheme.titleSmall,
              ),
            ),
            const SizedBox(height: 4),
            Wrap(
              spacing: 8,
              runSpacing: 4,
              children: [
                for (final unit in family.value) _choice(context, unit),
              ],
            ),
            const SizedBox(height: 12),
          ],
          _choice(context, HabitUnit.custom),
        ],
      ),
    ),
    actions: [
      TextButton(
        onPressed: () => Navigator.of(context).pop(),
        child: const Text('Annuler'),
      ),
    ],
  );

  Widget _choice(BuildContext context, HabitUnit unit) => ChoiceChip(
    key: ValueKey('habit-unit-${unit.name}'),
    label: Text(unit.label),
    selected: unit == selected,
    materialTapTargetSize: MaterialTapTargetSize.padded,
    visualDensity: VisualDensity.standard,
    onSelected: (_) => Navigator.of(context).pop(unit),
  );
}
