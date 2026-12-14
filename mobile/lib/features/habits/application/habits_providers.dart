import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_failure.dart';
import '../../authentication/application/session_controller.dart';
import '../../categories/application/categories_providers.dart';
import '../data/habit.dart';
import '../data/habits_api.dart';

final habitsRevisionProvider = StateProvider.autoDispose<int>((ref) => 0);

final habitDetailProvider = FutureProvider.autoDispose.family<Habit, String>((
  ref,
  id,
) {
  if (ref.watch(clientSessionProvider) == null) {
    throw ApiFailure.sessionExpired;
  }
  ref.watch(habitsRevisionProvider);
  ref.watch(categoriesRevisionProvider);
  return ref.watch(habitsApiProvider).detail(id);
});

final habitsListProvider =
    StateNotifierProvider.autoDispose<HabitsListController, HabitsListState>((
      ref,
    ) {
      final session = ref.watch(clientSessionProvider);
      final controller = HabitsListController(
        session == null ? null : ref.watch(habitsApiProvider),
      );
      ref.listen(habitsRevisionProvider, (_, _) {
        unawaited(controller.refresh());
      });
      ref.listen(categoriesRevisionProvider, (_, _) {
        unawaited(controller.refresh());
      });
      return controller;
    });

class HabitsListState {
  const HabitsListState({
    this.filters = defaultHabitFilters,
    this.items = const [],
    this.nextPage = 0,
    this.hasMore = false,
    this.loading = false,
    this.loadingMore = false,
    this.error,
  });

  final HabitFilters filters;
  final List<Habit> items;
  final int nextPage;
  final bool hasMore;
  final bool loading;
  final bool loadingMore;
  final Object? error;

  bool get hasFilters =>
      filters.search.trim().isNotEmpty ||
      filters.categoryId != null ||
      filters.state != null;
}

class HabitsListController extends StateNotifier<HabitsListState> {
  HabitsListController(this._api) : super(const HabitsListState()) {
    unawaited(refresh());
  }

  final HabitsApi? _api;
  Timer? _debounce;
  int _generation = 0;

  void changeFilters(HabitFilters filters, {bool debounce = false}) {
    if (state.filters == filters) return;
    final request = _start(filters);
    if (debounce) {
      _debounce = Timer(
        const Duration(milliseconds: 320),
        () => unawaited(_load(filters, request, 0, const [])),
      );
    } else {
      unawaited(_load(filters, request, 0, const []));
    }
  }

  Future<void> refresh() {
    final filters = state.filters;
    return _load(filters, _start(filters), 0, const []);
  }

  int _start(HabitFilters filters) {
    _debounce?.cancel();
    final request = ++_generation;
    state = HabitsListState(filters: filters, loading: true);
    return request;
  }

  Future<void> loadMore() async {
    final current = state;
    if (current.loading || current.loadingMore || !current.hasMore) return;
    state = HabitsListState(
      filters: current.filters,
      items: current.items,
      nextPage: current.nextPage,
      hasMore: true,
      loadingMore: true,
    );
    await _load(current.filters, _generation, current.nextPage, current.items);
  }

  Future<void> _load(
    HabitFilters filters,
    int generation,
    int page,
    List<Habit> previous,
  ) async {
    try {
      final api = _api;
      if (api == null) throw ApiFailure.sessionExpired;
      final result = await api.list(filters: filters, page: page);
      if (!mounted || generation != _generation) return;
      final items = {
        for (final item in previous) item.id: item,
        for (final item in result.items) item.id: item,
      };
      state = HabitsListState(
        filters: filters,
        items: List.unmodifiable(items.values),
        nextPage: result.page + 1,
        hasMore: result.page + 1 < result.totalPages,
      );
    } on Object catch (error) {
      if (!mounted || generation != _generation) return;
      state = HabitsListState(
        filters: filters,
        items: previous,
        nextPage: page,
        hasMore: page > 0,
        error: error,
      );
    }
  }

  @override
  void dispose() {
    _debounce?.cancel();
    super.dispose();
  }
}
