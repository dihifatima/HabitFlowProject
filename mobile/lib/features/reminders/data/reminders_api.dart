import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/network/authenticated_api.dart';
import '../../habits/data/habit.dart' show isHabitUuid;
import 'reminder.dart';

final remindersApiProvider = Provider(
  (ref) => RemindersApi(ref.watch(authenticatedApiProvider)),
);

class RemindersApi {
  const RemindersApi(this._api);

  final AuthenticatedApi _api;

  Future<List<Reminder>> list(String habitId) => _api.request(
    'GET',
    _collection(habitId),
    decode: (data) => List.unmodifiable((data as List).map(Reminder.fromJson)),
  );

  Future<Reminder> create(String habitId, ReminderDraft draft) =>
      _api.request(
        'POST',
        _collection(habitId),
        body: draft.toJson(),
        decode: Reminder.fromJson,
      );

  Future<Reminder> update(String habitId, String id, ReminderDraft draft) =>
      _api.request(
        'PUT',
        _item(habitId, id),
        body: draft.toJson(),
        decode: Reminder.fromJson,
      );

  Future<Reminder> setEnabled(String habitId, String id, bool enabled) =>
      _api.request(
        'PATCH',
        '${_item(habitId, id)}/enabled',
        body: {'enabled': enabled},
        decode: Reminder.fromJson,
      );

  Future<void> delete(String habitId, String id) =>
      _api.request('DELETE', _item(habitId, id), decode: (_) {});

  String _collection(String habitId) {
    if (!isHabitUuid(habitId)) {
      throw const ApiFailure(
        'Identifiant d’habitude invalide.',
        statusCode: 400,
      );
    }
    return '/api/client/habits/$habitId/reminders';
  }

  String _item(String habitId, String id) {
    if (!isHabitUuid(id)) {
      throw const ApiFailure('Identifiant de rappel invalide.', statusCode: 400);
    }
    return '${_collection(habitId)}/$id';
  }
}
