import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../../authentication/application/session_controller.dart';
import '../../categories/application/categories_providers.dart';
import '../../categories/data/category.dart';
import '../../categories/presentation/category_editor.dart';
import '../application/habits_providers.dart';
import '../data/habit.dart';
import '../data/habits_api.dart';
import 'habit_unit_picker.dart';

class HabitFormPage extends ConsumerWidget {
  const HabitFormPage({super.key, this.habitId});

  final String? habitId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final id = habitId;
    if (id == null) return const _HabitEditor();
    return _LoadedHabitEditor(
      key: ValueKey((id, ref.watch(clientSessionProvider))),
      id: id,
    );
  }
}

class _LoadedHabitEditor extends ConsumerStatefulWidget {
  const _LoadedHabitEditor({super.key, required this.id});

  final String id;

  @override
  ConsumerState<_LoadedHabitEditor> createState() => _LoadedHabitEditorState();
}

class _LoadedHabitEditorState extends ConsumerState<_LoadedHabitEditor> {
  Habit? _initialHabit;

  @override
  Widget build(BuildContext context) {
    final initial = _initialHabit;
    if (initial != null) return _HabitEditor(habit: initial);
    final id = widget.id;
    return ref
        .watch(habitDetailProvider(id))
        .when(
          skipLoadingOnRefresh: false,
          loading: () => HabitModulePage(
            backTo: '/habitudes/$id',
            showNavigation: false,
            child: const LoadingView(),
          ),
          error: (error, _) => HabitModulePage(
            backTo: '/habitudes/$id',
            showNavigation: false,
            child: ModuleError(
              error,
              onRetry: () => ref.invalidate(habitDetailProvider(id)),
            ),
          ),
          data: (habit) {
            // Refreshes must not replace the draft once editing has started.
            _initialHabit = habit;
            return _HabitEditor(habit: habit);
          },
        );
  }
}

class _HabitEditor extends ConsumerStatefulWidget {
  const _HabitEditor({this.habit});

  final Habit? habit;

  @override
  ConsumerState<_HabitEditor> createState() => _HabitEditorState();
}

class _HabitEditorState extends ConsumerState<_HabitEditor> {
  late final _title = TextEditingController(text: widget.habit?.title);
  late final _description = TextEditingController(
    text: widget.habit?.description,
  );
  HabitUnit? _unit;
  final _customUnit = TextEditingController();
  final _target = TextEditingController();
  late int? _categoryId = widget.habit?.category.id;
  HabitFrequency _frequency = HabitFrequency.daily;
  late DateTime _startDate = DateUtils.dateOnly(DateTime.now());

  @override
  void dispose() {
    _title.dispose();
    _description.dispose();
    _customUnit.dispose();
    _target.dispose();
    super.dispose();
  }

  Future<void> _createCategory() async {
    final category = await showCategoryEditor(context);
    if (mounted && category != null) {
      setState(() => _categoryId = category.id);
    }
  }

  Future<void> _selectDate() async {
    final day = await showDatePicker(
      context: context,
      initialDate: _startDate,
      firstDate: DateTime(1),
      lastDate: DateTime(9999, 12, 31),
      helpText: 'Date de début',
    );
    if (mounted && day != null) setState(() => _startDate = day);
  }

  Future<void> _save() async {
    final api = ref.read(habitsApiProvider);
    final details = HabitDetails(
      title: _title.text,
      description: _description.text,
      categoryId: _categoryId!,
    );
    final habit = widget.habit;
    late final Habit saved;
    try {
      saved = habit == null
          ? await api.create(
              NewHabit(
                details: details,
                unit: _unit!.value ?? _customUnit.text,
                frequency: _frequency,
                startDate: _startDate,
                initialTarget: parseInitialTarget(_target.text)!,
              ),
            )
          : await api.update(habit.id, details);
    } on ApiFailure catch (error) {
      if (mounted && error.errorCode == 'CATEGORY_NOT_FOUND') {
        ref.invalidate(visibleCategoriesProvider);
      }
      rethrow;
    }
    if (!mounted) return;
    final changes = ref.read(habitsRevisionProvider.notifier);
    context.go('/habitudes/${saved.id}');
    changes.state++;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(habit == null ? 'Habitude créée.' : 'Habitude modifiée.'),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final categories = ref.watch(visibleCategoriesProvider);
    final items = categories.asData?.value ?? const <HabitCategory>[];
    final selected = items.any((item) => item.id == _categoryId)
        ? _categoryId
        : null;
    final habit = widget.habit;
    final format = MaterialLocalizations.of(context).formatMediumDate;

    return HabitModulePage(
      backTo: habit == null ? '/habitudes' : '/habitudes/${habit.id}',
      showNavigation: false,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ModuleTitle(
            habit == null ? 'Nouvelle habitude' : 'Modifier l’habitude',
            subtitle: habit == null ? 'Définissez une cible mesurable.' : null,
          ),
          const SizedBox(height: 20),
          ActionForm(
            submitLabel: habit == null
                ? 'Créer mon habitude'
                : 'Enregistrer les modifications',
            onSubmit: _save,
            submitEnabled: categories.asData != null,
            fields: [
              TextFormField(
                key: const Key('habit-title'),
                controller: _title,
                maxLength: 90,
                decoration: const InputDecoration(labelText: 'Titre'),
                validator: (value) =>
                    _requiredText(value, 90, 'Saisissez un titre.'),
              ),
              TextFormField(
                key: const Key('habit-description'),
                controller: _description,
                maxLength: 400,
                minLines: 2,
                maxLines: 4,
                decoration: const InputDecoration(
                  labelText: 'Description (facultatif)',
                ),
                validator: (value) => _maximum(value, 400),
              ),
              if (categories.isLoading)
                const LoadingView()
              else if (categories.hasError)
                ModuleError(
                  categories.error!,
                  onRetry: () => ref.invalidate(visibleCategoriesProvider),
                )
              else
                DropdownButtonFormField<int>(
                  key: ValueKey(('habit-category', selected)),
                  initialValue: selected,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Catégorie'),
                  items: [
                    for (final category in items)
                      DropdownMenuItem(
                        value: category.id,
                        child: Text(
                          '${category.name} · ${category.isPersonal ? 'Personnelle' : 'Commune'}',
                          overflow: TextOverflow.ellipsis,
                        ),
                      ),
                  ],
                  onChanged: (id) => setState(() => _categoryId = id),
                  validator: (id) =>
                      id == null ? 'Choisissez une catégorie.' : null,
                ),
              Align(
                alignment: Alignment.centerLeft,
                child: TextButton.icon(
                  onPressed: _createCategory,
                  icon: const Icon(Icons.add_rounded),
                  label: const Text('Créer une catégorie personnelle'),
                ),
              ),
              if (habit == null) ...[
                const Text('Fréquence'),
                Wrap(
                  spacing: 8,
                  children: [
                    for (final frequency in HabitFrequency.values)
                      ChoiceChip(
                        label: Text(frequency.label),
                        selected: _frequency == frequency,
                        onSelected: (_) =>
                            setState(() => _frequency = frequency),
                      ),
                  ],
                ),
                TextFormField(
                  key: const Key('habit-target'),
                  controller: _target,
                  keyboardType: const TextInputType.numberWithOptions(
                    decimal: true,
                  ),
                  decoration: const InputDecoration(
                    labelText: 'Cible initiale',
                    hintText: 'Ex. 0,5',
                  ),
                  validator: (value) => parseInitialTarget(value ?? '') == null
                      ? 'Saisissez une quantité positive, avec au plus 3 décimales et 9 chiffres entiers.'
                      : null,
                ),
                HabitUnitPicker(
                  key: const Key('habit-unit'),
                  value: _unit,
                  onChanged: (unit) => setState(() => _unit = unit),
                ),
                if (_unit == HabitUnit.custom)
                  TextFormField(
                    key: const Key('habit-custom-unit'),
                    controller: _customUnit,
                    maxLength: 16,
                    decoration: const InputDecoration(
                      labelText: 'Votre unité',
                      hintText: 'Ex. tasses',
                    ),
                    validator: (value) => _requiredText(
                      value,
                      16,
                      'Saisissez une unité personnalisée.',
                    ),
                  ),
                OutlinedButton.icon(
                  key: const Key('habit-start-date'),
                  onPressed: _selectDate,
                  icon: const Icon(Icons.calendar_today_outlined),
                  label: Text('Date de début · ${format(_startDate)}'),
                ),
              ] else
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text('Unité · ${habit.unit}'),
                        Text('Fréquence · ${habit.frequency.label}'),
                        Text('Date de début · ${format(habit.startDate)}'),
                      ],
                    ),
                  ),
                ),
            ],
          ),
        ],
      ),
    );
  }

  String? _requiredText(String? value, int limit, String missing) {
    if (value == null || value.trim().isEmpty) return missing;
    return _maximum(value, limit);
  }

  String? _maximum(String? value, int limit) =>
      (value?.trim().length ?? 0) > limit
      ? 'Utilisez au plus $limit caractères.'
      : null;
}
