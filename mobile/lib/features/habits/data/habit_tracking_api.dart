import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/network/authenticated_api.dart';
import 'habit.dart';

final habitTrackingApiProvider = Provider(
  (ref) => HabitTrackingApi(ref.watch(authenticatedApiProvider)),
);

class HabitTrackingApi {
  const HabitTrackingApi(this._api);

  final AuthenticatedApi _api;

  Future<List<HabitGoal>> goals(String habitId) => _api.request(
    'GET',
    _habitResource(habitId, 'goals'),
    decode: (data) => (data as List).map(HabitGoal.fromJson).toList(),
  );

  Future<HabitGoal?> applicableGoal(String habitId, DateTime date) async {
    try {
      return await _api.request(
        'GET',
        '${_habitResource(habitId, 'goals')}/applicable',
        query: {'date': isoHabitDate(date)},
        decode: HabitGoal.fromJson,
      );
    } on ApiFailure catch (failure) {
      if (failure.statusCode == 404 && failure.errorCode == 'GOAL_NOT_FOUND') {
        return null;
      }
      rethrow;
    }
  }

  Future<HabitGoal> scheduleGoal(String habitId, num target, String timeZone) =>
      _writeGoal('POST', _habitResource(habitId, 'goals'), target, timeZone);

  Future<HabitGoal> updateGoal(String id, num target, String timeZone) =>
      _writeGoal('PUT', _resource('goals', id), target, timeZone);

  Future<HabitGoal> _writeGoal(
    String method,
    String path,
    num target,
    String timeZone,
  ) => _api.request(
    method,
    path,
    body: {'target': target, 'timeZone': timeZone},
    decode: HabitGoal.fromJson,
  );

  Future<void> deleteGoal(String id, String timeZone) => _api.request(
    'DELETE',
    _resource('goals', id),
    query: {'timeZone': timeZone},
    decode: (_) {},
  );

  Future<HabitRecordPage> records(
    String habitId, {
    DateTime? from,
    DateTime? to,
    int page = 0,
    int size = 20,
  }) => _api.request(
    'GET',
    _habitResource(habitId, 'records'),
    query: {
      if (from != null) 'from': isoHabitDate(from),
      if (to != null) 'to': isoHabitDate(to),
      'page': page,
      'size': size,
    },
    decode: HabitRecordPage.fromJson,
  );

  Future<HabitRecord> addRecord(
    String habitId, {
    required DateTime date,
    required num quantity,
    required String clientKey,
    required String timeZone,
  }) => _api.request(
    'POST',
    _habitResource(habitId, 'records'),
    body: {
      'recordDate': isoHabitDate(date),
      'quantity': quantity,
      'clientKey': clientKey,
      'timeZone': timeZone,
    },
    decode: HabitRecord.fromJson,
  );

  Future<HabitRecord> updateRecord(
    String id, {
    required DateTime date,
    required num quantity,
    required String timeZone,
  }) => _api.request(
    'PUT',
    _resource('records', id),
    body: {
      'recordDate': isoHabitDate(date),
      'quantity': quantity,
      'timeZone': timeZone,
    },
    decode: HabitRecord.fromJson,
  );

  Future<void> deleteRecord(String id) =>
      _api.request('DELETE', _resource('records', id), decode: (_) {});

  String _habitResource(String id, String child) =>
      '${_resource('habits', id)}/$child';

  String _resource(String resource, String id) {
    if (!isHabitUuid(id)) {
      throw const ApiFailure('Identifiant invalide.', statusCode: 400);
    }
    return '/api/client/$resource/$id';
  }
}
