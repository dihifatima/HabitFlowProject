import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../application/categories_providers.dart';
import '../data/categories_api.dart';
import '../data/category.dart';
import 'category_icon_picker.dart';

Future<HabitCategory?> showCategoryEditor(
  BuildContext context, {
  HabitCategory? category,
}) {
  return showModuleDialog<HabitCategory>(
    context,
    (context) => _CategoryEditor(category: category),
  );
}

class _CategoryEditor extends ConsumerStatefulWidget {
  const _CategoryEditor({this.category});

  final HabitCategory? category;

  @override
  ConsumerState<_CategoryEditor> createState() => _CategoryEditorState();
}

class _CategoryEditorState extends ConsumerState<_CategoryEditor> {
  late final _name = TextEditingController(text: widget.category?.name);
  late String? _icon = widget.category?.icon;

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    final draft = CategoryDraft(name: _name.text, icon: _icon);
    final api = ref.read(categoriesApiProvider);
    final existing = widget.category;
    final saved = existing == null
        ? await api.create(draft)
        : await api.update(existing.id, draft);
    if (!mounted) return;
    ref.read(categoriesRevisionProvider.notifier).state++;
    Navigator.of(context).pop(saved);
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    scrollable: true,
    title: Text(
      widget.category == null ? 'Nouvelle catégorie' : 'Modifier la catégorie',
    ),
    content: SizedBox(
      width: 420,
      child: ActionForm(
        fields: [
          TextFormField(
            key: const Key('category-name'),
            controller: _name,
            maxLength: 100,
            decoration: const InputDecoration(labelText: 'Nom'),
            validator: (value) => value == null || value.trim().isEmpty
                ? 'Saisissez le nom de la catégorie.'
                : value.trim().length > 100
                ? 'Utilisez au plus 100 caractères.'
                : null,
          ),
          CategoryIconPicker(
            value: _icon,
            onChanged: (value) => setState(() => _icon = value),
          ),
        ],
        submitLabel: widget.category == null
            ? 'Créer la catégorie'
            : 'Enregistrer la catégorie',
        onSubmit: _save,
        alternativeLabel: 'Annuler',
        onAlternative: () async => Navigator.of(context).pop(),
      ),
    ),
  );
}
