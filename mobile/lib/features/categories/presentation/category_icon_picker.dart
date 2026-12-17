import 'package:flutter/material.dart';

import '../../../core/ui/habit_module_ui.dart';

enum _CategoryIcon {
  water('droplet', 'Hydratation', Icons.water_drop_outlined),
  reading('book', 'Lecture', Icons.menu_book_outlined),
  exercise('fitness', 'Activité physique', Icons.fitness_center_outlined),
  sleep('moon', 'Sommeil', Icons.bedtime_outlined),
  wellbeing('wellbeing', 'Bien-être', Icons.favorite_border_rounded),
  walking('activity', 'Marche', Icons.directions_walk_outlined),
  food('nutrition', 'Nutrition', Icons.restaurant_outlined),
  health('health', 'Santé', Icons.medical_services_outlined),
  meditation('meditation', 'Méditation', Icons.self_improvement_outlined),
  study('study', 'Études', Icons.school_outlined),
  work('work', 'Travail', Icons.work_outline_rounded),
  music('music', 'Musique', Icons.music_note_outlined),
  planning('organization', 'Organisation', Icons.checklist_rounded),
  budget('budget', 'Budget', Icons.account_balance_wallet_outlined),
  nature('nature', 'Nature', Icons.eco_outlined),
  reminder('bell', 'Rappel', Icons.notifications_none_rounded);

  const _CategoryIcon(this.key, this.label, this.icon);

  final String key;
  final String label;
  final IconData icon;

  static final byKey = {for (final choice in values) choice.key: choice};
}

IconData categoryIcon(String? key) =>
    _CategoryIcon.byKey[key]?.icon ?? Icons.category_outlined;

class CategoryIconPicker extends StatelessWidget {
  const CategoryIconPicker({
    super.key,
    required this.value,
    required this.onChanged,
  });

  final String? value;
  final ValueChanged<String?> onChanged;

  Future<void> _pick(BuildContext context) async {
    FocusScope.of(context).unfocus();
    final icon = await showModuleDialog<_CategoryIcon>(
      context,
      (context) => AlertDialog(
        scrollable: true,
        title: const Text('Choisir une icône'),
        content: SizedBox(
          width: 420,
          child: Wrap(
            spacing: 8,
            runSpacing: 4,
            children: [
              for (final choice in _CategoryIcon.values)
                ChoiceChip(
                  key: ValueKey('category-icon-${choice.key}'),
                  avatar: Icon(choice.icon),
                  label: Text(choice.label),
                  selected: choice.key == value,
                  materialTapTargetSize: MaterialTapTargetSize.padded,
                  visualDensity: VisualDensity.standard,
                  onSelected: (_) => Navigator.of(context).pop(choice),
                ),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: const Text('Annuler'),
          ),
        ],
      ),
    );
    if (context.mounted && icon != null) onChanged(icon.key);
  }

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      ModulePickerButton(
        key: const Key('category-icon'),
        label: 'Icône (facultatif)',
        value:
            _CategoryIcon.byKey[value]?.label ??
            (value == null ? 'Choisir une icône' : 'Icône existante'),
        icon: categoryIcon(value),
        onPressed: () => _pick(context),
      ),
      if (value != null)
        TextButton.icon(
          onPressed: () => onChanged(null),
          icon: const Icon(Icons.close_rounded),
          label: const Text('Retirer l’icône'),
        ),
    ],
  );
}
