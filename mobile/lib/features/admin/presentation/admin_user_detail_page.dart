import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../data/admin_api.dart';
import 'admin_ui.dart';

class AdminUserDetailPage extends ConsumerWidget {
  const AdminUserDetailPage({super.key, required this.id});

  final int id;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return AdminScaffold(
      index: 1,
      backTo: '/admin/comptes',
      title: 'Détail du compte',
      subtitle: 'Informations, statut et rôles',
      children: ref
          .watch(adminAccountProvider(id))
          .when(
            loading: () => const [LoadingView()],
            error: (e, _) => [
              SizedBox(
                height: 240,
                child: ErrorView(
                  e,
                  onRetry: () => ref.invalidate(adminAccountProvider(id)),
                ),
              ),
            ],
            data: (a) => [
              _Body(
                key: ValueKey('${a.id}${a.status}${a.roles.join()}'),
                account: a,
              ),
            ],
          ),
    );
  }
}

class _Body extends ConsumerStatefulWidget {
  const _Body({super.key, required this.account});

  final AdminAccount account;

  @override
  ConsumerState<_Body> createState() => _BodyState();
}

class _BodyState extends ConsumerState<_Body> {
  late final Set<String> _roles = {...widget.account.roles};

  void _refresh() {
    ref.invalidate(adminAccountProvider(widget.account.id));
    ref.invalidate(adminAccountsProvider);
    ref.invalidate(adminStatsProvider);
    ref.invalidate(adminRolesProvider);
  }

  Future<String?> _askReason(String name) {
    var reason = '';
    return showDialog<String>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text('Désactiver $name ?'),
        content: TextField(
          maxLength: 255,
          decoration: const InputDecoration(labelText: 'Motif (facultatif)'),
          onChanged: (v) => reason = v.trim(),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog),
            child: const Text('Annuler'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, reason),
            child: const Text('Désactiver'),
          ),
        ],
      ),
    );
  }

  Future<void> _toggle() async {
    final a = widget.account;
    String? reason;
    if (a.isActive) {
      reason = await _askReason(a.name);
      if (reason == null) return;
    } else if (!await confirm(context, 'Réactiver ${a.name} ?', 'Réactiver')) {
      return;
    }
    if (!mounted) return;
    await runAdminAction(
      context,
      () async {
        await ref
            .read(adminApiProvider)
            .setBlocked(a.id, a.isActive, reason: reason);
        if (mounted) _refresh();
      },
      success: 'Statut mis à jour.',
      conflict: 'Ce changement de statut est impossible pour ce compte.',
    );
  }

  Future<void> _saveRoles() async {
    final a = widget.account;
    final adminChanged = _roles.contains('ADMIN') != a.roles.contains('ADMIN');
    if (adminChanged &&
        !await confirm(
          context,
          _roles.contains('ADMIN')
              ? 'Donner le rôle ADMIN à ${a.name} ?'
              : 'Retirer le rôle ADMIN à ${a.name} ?',
          'Confirmer',
        )) {
      return;
    }
    if (!mounted) return;
    await runAdminAction(
      context,
      () async {
        await ref.read(adminApiProvider).updateRoles(a.id, _roles.toList());
        if (mounted) _refresh();
      },
      success: 'Rôles mis à jour.',
      conflict:
          'Modification impossible : un administrateur doit toujours rester, '
          'et un compte archivé ne peut pas être modifié.',
    );
  }

  Widget _info(String label, String value) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 6),
    child: Row(
      children: [
        Expanded(
          child: Text(label, style: const TextStyle(color: muted)),
        ),
        Flexible(
          child: Text(
            value,
            textAlign: TextAlign.end,
            style: const TextStyle(fontWeight: FontWeight.w700, color: ink),
          ),
        ),
      ],
    ),
  );

  @override
  Widget build(BuildContext context) {
    final a = widget.account;
    final available =
        ref
            .watch(adminRolesProvider)
            .valueOrNull
            ?.map((r) => r.name)
            .toList() ??
        a.roles;
    final changed =
        _roles.length != a.roles.length || !_roles.containsAll(a.roles);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: Colors.white,
            border: Border.all(color: line),
            borderRadius: BorderRadius.circular(20),
          ),
          child: Column(
            children: [
              Row(
                children: [
                  CircleAvatar(
                    radius: 24,
                    backgroundColor: mist,
                    child: Text(
                      a.name.isEmpty ? '?' : a.name[0].toUpperCase(),
                      style: const TextStyle(
                        fontWeight: FontWeight.w800,
                        color: ink,
                      ),
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          a.name,
                          style: const TextStyle(
                            fontWeight: FontWeight.w800,
                            fontSize: 16,
                            color: ink,
                          ),
                        ),
                        Text(
                          a.email,
                          style: const TextStyle(fontSize: 12, color: muted),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const Divider(height: 24, color: line),
              _info('Statut', a.statusLabel),
              _info('E-mail activé', a.enabled ? 'Oui' : 'Non'),
              _info('Inscrit le', formatDate(a.createdAt)),
              _info('Dernière activité', formatDate(a.lastActiveAt)),
              if (!a.isActive && !a.isArchived)
                _info(
                  'Motif',
                  (a.blockReason ?? '').isEmpty ? '—' : a.blockReason!,
                ),
            ],
          ),
        ),
        const SizedBox(height: 20),
        const Text(
          'Rôles',
          style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          children: [
            for (final r in available)
              FilterChip(
                label: Text(r),
                selected: _roles.contains(r),
                showCheckmark: false,
                selectedColor: mist,
                backgroundColor: Colors.white,
                side: const BorderSide(color: line),
                onSelected: a.isArchived
                    ? null
                    : (on) =>
                          setState(() => on ? _roles.add(r) : _roles.remove(r)),
              ),
          ],
        ),
        const SizedBox(height: 12),
        OutlinedButton(
          onPressed: changed && _roles.isNotEmpty && !a.isArchived
              ? _saveRoles
              : null,
          child: const Text('Enregistrer les rôles'),
        ),
        const SizedBox(height: 20),
        if (!a.isArchived)
          FilledButton(
            onPressed: _toggle,
            child: Text(
              a.isActive ? 'Désactiver le compte' : 'Réactiver le compte',
            ),
          ),
      ],
    );
  }
}
