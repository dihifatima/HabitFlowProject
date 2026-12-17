import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_navigation.dart';
import '../../../core/ui/account_ui.dart';
import '../../profile/data/profile_api.dart';
import '../data/notifications_api.dart';

class NotificationsPage extends ConsumerStatefulWidget {
  const NotificationsPage({super.key});

  @override
  ConsumerState<NotificationsPage> createState() => _NotificationsPageState();
}

class _NotificationsPageState extends ConsumerState<NotificationsPage> {
  final _pending = <int>{};

  Future<void> _markRead(int id) async {
    if (!_pending.add(id)) return;
    setState(() {});
    try {
      await ref.read(notificationsApiProvider).markRead(id);
      if (!mounted) return;
      await _refresh();
    } on ApiFailure catch (error) {
      if (mounted) showConfirmation(context, error.message);
    } finally {
      if (mounted) setState(() => _pending.remove(id));
    }
  }

  Future<void> _refresh() async {
    ref.invalidate(unreadNotificationsProvider);
    final refreshed = ref.refresh(notificationsProvider.future);
    try {
      await refreshed;
    } on ApiFailure {
      // The list provider exposes the failure and retry action.
    }
  }

  @override
  Widget build(BuildContext context) {
    final notifications = ref.watch(notificationsProvider);
    return Scaffold(
      appBar: AppBar(
        title: const Text('Notifications'),
        actions: [
          IconButton(
            tooltip: 'Préférences de notifications',
            icon: const Icon(Icons.tune_rounded),
            onPressed: () => context.go('/notifications/preferences'),
          ),
        ],
      ),
      bottomNavigationBar: const AccountNavigation(
        selected: AccountDestination.notifications,
      ),
      body: notifications.when(
        loading: () => const LoadingView(),
        error: (error, _) => ErrorView(error, onRetry: _refresh),
        data: (entries) {
          if (entries.isEmpty) {
            return PageBody(
              onRefresh: _refresh,
              child: const FeedbackBanner(
                'Vous n’avez pas encore de notifications.',
              ),
            );
          }
          return SafeArea(
            top: false,
            child: Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 580),
                child: RefreshIndicator(
                  onRefresh: _refresh,
                  child: ListView.separated(
                    physics: const AlwaysScrollableScrollPhysics(),
                    padding: const EdgeInsets.fromLTRB(24, 16, 24, 32),
                    itemCount: entries.length,
                    separatorBuilder: (_, _) => const SizedBox(height: 8),
                    itemBuilder: (context, index) {
                      final entry = entries[index];
                      return _NotificationTile(
                        entry: entry,
                        pending: _pending.contains(entry.id),
                        onRead: () => _markRead(entry.id),
                      );
                    },
                  ),
                ),
              ),
            ),
          );
        },
      ),
    );
  }
}

class _NotificationTile extends StatelessWidget {
  const _NotificationTile({
    required this.entry,
    required this.pending,
    required this.onRead,
  });

  final InboxNotification entry;
  final bool pending;
  final VoidCallback onRead;

  @override
  Widget build(BuildContext context) {
    final date = entry.createdAt;
    final locale = MaterialLocalizations.of(context);
    final dateLabel = date == null
        ? null
        : '${locale.formatMediumDate(date)} · ${locale.formatTimeOfDay(TimeOfDay.fromDateTime(date))}';
    final colors = Theme.of(context).colorScheme;
    return Card(
      color: entry.read ? null : colors.primaryContainer,
      child: ListTile(
        leading: Icon(
          entry.read
              ? Icons.notifications_none_rounded
              : Icons.notifications_active_outlined,
        ),
        title: Text(entry.read ? 'Notification lue' : 'Notification non lue'),
        subtitle: dateLabel == null ? null : Text(dateLabel),
        trailing: entry.read
            ? null
            : pending
            ? const SizedBox.square(
                dimension: 24,
                child: CircularProgressIndicator(strokeWidth: 2),
              )
            : IconButton(
                tooltip: 'Marquer comme lue',
                onPressed: onRead,
                icon: const Icon(Icons.done_rounded),
              ),
      ),
    );
  }
}

class NotificationPreferencesPage extends ConsumerWidget {
  const NotificationPreferencesPage({super.key, required this.backTo});

  final String backTo;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profile = ref.watch(profileProvider);
    return Scaffold(
      appBar: AppBar(
        leading: BackButton(onPressed: () => context.go(backTo)),
        title: const Text('Préférences de notifications'),
      ),
      body: profile.when(
        loading: () => const LoadingView(),
        error: (error, _) =>
            ErrorView(error, onRetry: () => ref.invalidate(profileProvider)),
        data: (user) => PageBody(
          child: _PreferencesForm(key: ValueKey(user.id), user: user),
        ),
      ),
    );
  }
}

class _PreferencesForm extends ConsumerStatefulWidget {
  const _PreferencesForm({super.key, required this.user});

  final UserProfile user;

  @override
  ConsumerState<_PreferencesForm> createState() => _PreferencesFormState();
}

class _PreferencesFormState extends ConsumerState<_PreferencesForm> {
  late bool _enabled = widget.user.notificationEnabled;
  late NotificationFrequency? _frequency = widget.user.notificationFrequency;

  @override
  Widget build(BuildContext context) {
    return ActionForm(
      fields: [
        Card(
          child: SwitchListTile(
            title: const Text('Activer les notifications'),
            value: _enabled,
            onChanged: (enabled) => setState(() => _enabled = enabled),
          ),
        ),
        DropdownButtonFormField<NotificationFrequency>(
          initialValue: _frequency,
          decoration: const InputDecoration(labelText: 'Fréquence'),
          isExpanded: true,
          items: [
            for (final frequency in NotificationFrequency.values)
              DropdownMenuItem(value: frequency, child: Text(frequency.label)),
          ],
          onChanged: (value) => _frequency = value,
          validator: (value) =>
              value == null ? 'Choisissez une fréquence.' : null,
        ),
      ],
      submitLabel: 'Enregistrer les préférences',
      onSubmit: () async {
        final enabled = _enabled;
        final frequency = _frequency!;
        await ref
            .read(profileApiProvider)
            .updateNotifications(enabled, frequency);
        if (!context.mounted) return;
        ref.invalidate(profileProvider);
        showConfirmation(context, 'Préférences enregistrées.');
      },
    );
  }
}
