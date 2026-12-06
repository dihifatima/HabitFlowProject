import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/authenticated_api.dart';

final profileApiProvider = Provider(
  (ref) => ProfileApi(ref.watch(authenticatedApiProvider)),
);

final profileProvider = FutureProvider.autoDispose<UserProfile>(
  (ref) => ref.watch(profileApiProvider).getProfile(),
);

enum NotificationFrequency {
  realtime('REALTIME', 'En temps réel'),
  daily('DAILY_SUMMARY', 'Résumé quotidien'),
  weekly('WEEKLY_SUMMARY', 'Résumé hebdomadaire');

  const NotificationFrequency(this.value, this.label);

  final String value;
  final String label;

  static NotificationFrequency? fromJson(Object? value) =>
      values.where((frequency) => frequency.value == value).firstOrNull;
}

class UserProfile {
  UserProfile.fromJson(Object? data) : this._(data as Map<String, dynamic>);

  UserProfile._(Map<String, dynamic> json)
    : id = json['id'] as int,
      email = json['email'] as String,
      fullName = json['fullName'] as String,
      roles = List<String>.unmodifiable(json['roles'] as List),
      profilePicture = json['profilePicture'] as String?,
      notificationEnabled = json['notificationEnabled'] as bool,
      notificationFrequency = NotificationFrequency.fromJson(
        json['notificationFrequency'],
      ),
      onboardingCompleted = json['onboardingCompleted'] as bool,
      createdAt = DateTime.tryParse(json['createdAt'] as String? ?? '');

  final int id;
  final String email;
  final String fullName;
  final List<String> roles;
  final String? profilePicture;
  final bool notificationEnabled;
  final NotificationFrequency? notificationFrequency;
  final bool onboardingCompleted;
  final DateTime? createdAt;
}

class ProfileApi {
  ProfileApi(this._api);

  final AuthenticatedApi _api;
  static const _path = 'client/profile';

  Future<UserProfile> getProfile() =>
      _api.request('GET', _path, decode: UserProfile.fromJson);

  Future<UserProfile> updateProfile(String firstname, String lastname) =>
      _api.request(
        'PUT',
        _path,
        body: {'firstname': firstname, 'lastname': lastname},
        decode: UserProfile.fromJson,
      );

  Future<UserProfile> updatePicture(String profilePicture) => _api.request(
    'PUT',
    '$_path/picture',
    body: {'profilePicture': profilePicture},
    decode: UserProfile.fromJson,
  );

  Future<void> updatePassword(String currentPassword, String newPassword) =>
      _api.request(
        'PUT',
        '$_path/password',
        body: {'currentPassword': currentPassword, 'newPassword': newPassword},
        decode: (_) {},
      );

  Future<UserProfile> updateNotifications(
    bool enabled,
    NotificationFrequency frequency,
  ) => _api.request(
    'PUT',
    '$_path/notifications',
    body: {
      'notificationsEnabled': enabled,
      'notificationFrequency': frequency.value,
    },
    decode: UserProfile.fromJson,
  );

  Future<void> deleteAccount(String password) => _api.request(
    'DELETE',
    _path,
    body: {'password': password},
    decode: (_) {},
  );
}
