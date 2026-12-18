import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_ui.dart';
import '../../authentication/application/session_controller.dart';

const ink = Color(0xFF1E293B);
const action = Color(0xFF254E91);
const mist = Color(0xFFE6EDF8);
const background = Color(0xFFF8FAFC);
const line = Color(0xFFDCE3ED);
const muted = Color(0xFF64748B);

Future<bool> confirm(BuildContext context, String title, String yes) async =>
    await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(title),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog, false),
            child: const Text('Annuler'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, true),
            child: Text(yes),
          ),
        ],
      ),
    ) ??
    false;

Future<void> runAdminAction(
  BuildContext context,
  Future<void> Function() run, {
  required String success,
  String? conflict,
}) async {
  try {
    await run();
    if (context.mounted) showConfirmation(context, success);
  } on ApiFailure catch (e) {
    if (!context.mounted) return;
    showConfirmation(
      context,
      e.statusCode == 409 && conflict != null ? conflict : e.message,
    );
  }
}

class AdminScaffold extends ConsumerWidget {
  const AdminScaffold({
    super.key,
    this.backTo = '/admin/tableau',
    required this.index,
    required this.title,
    required this.subtitle,
    required this.children,
  });

  final String backTo;
  final int index;
  final String title;
  final String subtitle;
  final List<Widget> children;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final shape = RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(14),
    );
    final base = Theme.of(context);
    return Theme(
      data: base.copyWith(
        colorScheme: base.colorScheme.copyWith(primary: action, onSurface: ink),
        filledButtonTheme: FilledButtonThemeData(
          style: FilledButton.styleFrom(
            backgroundColor: action,
            foregroundColor: Colors.white,
            minimumSize: const Size(0, 52),
            shape: shape,
          ),
        ),
        outlinedButtonTheme: OutlinedButtonThemeData(
          style: OutlinedButton.styleFrom(
            backgroundColor: Colors.white,
            foregroundColor: action,
            side: const BorderSide(color: line),
            minimumSize: const Size(0, 52),
            shape: shape,
          ),
        ),
      ),
      child: Scaffold(
        backgroundColor: background,
        body: SafeArea(
          child: ListView(
            padding: const EdgeInsets.fromLTRB(24, 16, 24, 24),
            children: [
              Align(
                alignment: Alignment.centerLeft,
                child: IconButton(
                  tooltip: 'Retour',
                  onPressed: () => context.go(backTo),
                  icon: const Icon(Icons.chevron_left, color: ink),
                  style: IconButton.styleFrom(
                    backgroundColor: Colors.white,
                    side: const BorderSide(color: line),
                  ),
                ),
              ),
              const SizedBox(height: 20),
              FittedBox(
                fit: BoxFit.scaleDown,
                alignment: Alignment.centerLeft,
                child: Text(
                  title,
                  style: const TextStyle(
                    fontSize: 34,
                    fontWeight: FontWeight.w800,
                    color: ink,
                  ),
                ),
              ),
              const SizedBox(height: 4),
              Text(subtitle, style: const TextStyle(color: muted)),
              const SizedBox(height: 24),
              ...children,
            ],
          ),
        ),
        bottomNavigationBar: _AdminNav(
          index: index,
          onQuit: () async {
            if (await confirm(context, 'Se déconnecter ?', 'Quitter')) {
              await ref
                  .read(sessionProvider)
                  .signOut(confirmation: 'Vous êtes déconnecté.');
            }
          },
        ),
      ),
    );
  }
}

class _AdminNav extends StatelessWidget {
  const _AdminNav({required this.index, required this.onQuit});

  final int index;
  final VoidCallback onQuit;

  @override
  Widget build(BuildContext context) {
    Widget item(int i, IconData icon, String label, VoidCallback onTap) {
      final selected = i == index;
      return Expanded(
        child: InkWell(
          onTap: onTap,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 56,
                height: 30,
                decoration: BoxDecoration(
                  color: selected ? mist : null,
                  borderRadius: BorderRadius.circular(16),
                ),
                child: Icon(icon, size: 21, color: selected ? action : muted),
              ),
              const SizedBox(height: 4),
              Text(
                label,
                style: TextStyle(
                  fontSize: 11,
                  color: selected ? ink : muted,
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w400,
                ),
              ),
            ],
          ),
        ),
      );
    }

    return Material(
      color: Colors.white,
      shape: const Border(top: BorderSide(color: line)),
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 10),
          child: Row(
            children: [
              item(
                0,
                Icons.dashboard_outlined,
                'Tableau',
                () => context.go('/admin/tableau'),
              ),
              item(
                1,
                Icons.people_outline,
                'Comptes',
                () => context.go('/admin/comptes'),
              ),
              item(
                2,
                Icons.format_list_bulleted,
                'Référentiel',
                () => context.go('/admin/categories'),
              ),
              item(
                3,
                Icons.account_circle_outlined,
                'Profil',
                () => context.go('/profil'),
              ),
              item(4, Icons.chevron_left, 'Quitter', onQuit),
            ],
          ),
        ),
      ),
    );
  }
}

class AdminTile extends StatelessWidget {
  const AdminTile({
    super.key,
    required this.icon,
    required this.title,
    this.subtitle,
    this.trailing,
    required this.onTap,
  });

  final IconData icon;
  final String title;
  final String? subtitle;
  final Widget? trailing;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Material(
        color: Colors.white,
        shape: RoundedRectangleBorder(
          side: const BorderSide(color: line),
          borderRadius: BorderRadius.circular(14),
        ),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Row(
              children: [
                Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(
                    color: mist,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Icon(icon, size: 20, color: action),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        title,
                        style: const TextStyle(
                          fontWeight: FontWeight.w700,
                          color: ink,
                        ),
                      ),
                      if (subtitle != null)
                        Text(
                          subtitle!,
                          style: const TextStyle(fontSize: 12, color: muted),
                        ),
                    ],
                  ),
                ),
                ?trailing,
              ],
            ),
          ),
        ),
      ),
    );
  }
}
