import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_failure.dart';
import '../../authentication/application/session_controller.dart';
import '../data/categories_api.dart';
import '../data/category.dart';

final categoriesRevisionProvider = StateProvider.autoDispose<int>((ref) => 0);

final visibleCategoriesProvider =
    FutureProvider.autoDispose<List<HabitCategory>>((ref) {
      if (ref.watch(clientSessionProvider) == null) {
        throw ApiFailure.sessionExpired;
      }
      ref.watch(categoriesRevisionProvider);
      return ref.watch(categoriesApiProvider).list();
    });
