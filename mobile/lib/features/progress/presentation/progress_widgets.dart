import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../core/ui/account_navigation.dart';
import '../data/progress_api.dart';

const hfInk = Color(0xFF1E293B);
const hfAction = Color(0xFF254E91);
const hfMist = Color(0xFFE6EDF8);
const hfBg = Color(0xFFF8FAFC);
const hfLine = Color(0xFFDCE3ED);
const hfMuted = Color(0xFF64748B);
const hfSage = Color(0xFFDCEEE3);
const hfSageInk = Color(0xFF2F6B4F);
const hfSky = Color(0xFFA9C9D1);
const hfSand = Color(0xFFF3E6C9);
const hfBrown = Color(0xFF8A6A2F);

String fmt(num v) {
  var s = v.toStringAsFixed(2);
  s = s.replaceFirst(RegExp(r'0+$'), '').replaceFirst(RegExp(r'\.$'), '');
  return s.replaceAll('.', ',');
}

const _months = [
  'janv.',
  'févr.',
  'mars',
  'avr.',
  'mai',
  'juin',
  'juil.',
  'août',
  'sept.',
  'oct.',
  'nov.',
  'déc.',
];
String shortDate(DateTime d) => '${d.day} ${_months[d.month - 1]}';
String longDate(DateTime d) => '${shortDate(d)} ${d.year}';

String rangeLabel(DateTime a, DateTime b) {
  if (a == b) return shortDate(a);
  if (a.month == b.month) return '${a.day}–${b.day} ${_months[a.month - 1]}';
  return '${shortDate(a)} – ${shortDate(b)}';
}

class PScaffold extends StatelessWidget {
  const PScaffold({
    super.key,
    required this.title,
    required this.subtitle,
    required this.children,
    this.backTo,
    this.onRefresh,
  });

  final String title, subtitle;
  final List<Widget> children;
  final String? backTo;
  final Future<void> Function()? onRefresh;

  @override
  Widget build(BuildContext context) {
    final list = ListView(
      physics: const AlwaysScrollableScrollPhysics(),
      padding: const EdgeInsets.fromLTRB(24, 16, 24, 32),
      children: [
        if (backTo != null)
          Align(
            alignment: Alignment.centerLeft,
            child: IconButton(
              tooltip: 'Retour',
              onPressed: () => context.go(backTo!),
              icon: const Icon(Icons.chevron_left, color: hfInk),
              style: IconButton.styleFrom(
                backgroundColor: Colors.white,
                side: const BorderSide(color: hfLine),
              ),
            ),
          ),
        SizedBox(height: backTo != null ? 20 : 8),
        FittedBox(
          fit: BoxFit.scaleDown,
          alignment: Alignment.centerLeft,
          child: Text(
            title,
            style: const TextStyle(
              fontSize: 34,
              fontWeight: FontWeight.w800,
              color: hfInk,
            ),
          ),
        ),
        const SizedBox(height: 4),
        Text(subtitle, style: const TextStyle(color: hfMuted)),
        const SizedBox(height: 20),
        ...children,
      ],
    );
    return Scaffold(
      backgroundColor: hfBg,
      bottomNavigationBar: const AccountNavigation(
        selected: AccountDestination.progress,
      ),
      body: SafeArea(
        child: onRefresh == null
            ? list
            : RefreshIndicator(onRefresh: onRefresh!, child: list),
      ),
    );
  }
}

class PCard extends StatelessWidget {
  const PCard({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.all(16),
  });

  final Widget child;
  final EdgeInsets padding;

  @override
  Widget build(BuildContext context) => Container(
    padding: padding,
    decoration: BoxDecoration(
      color: Colors.white,
      borderRadius: BorderRadius.circular(18),
      border: Border.all(color: hfLine),
      boxShadow: const [
        BoxShadow(
          color: Color(0x0F152C36),
          blurRadius: 14,
          offset: Offset(0, 5),
        ),
      ],
    ),
    child: child,
  );
}

class PTitle extends StatelessWidget {
  const PTitle(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: 24, bottom: 12),
    child: Text(
      text,
      style: const TextStyle(
        fontSize: 17,
        fontWeight: FontWeight.w800,
        color: hfInk,
      ),
    ),
  );
}

class PBar extends StatelessWidget {
  const PBar(this.value, {super.key, this.color = hfAction});

  final double value;
  final Color color;

  @override
  Widget build(BuildContext context) => ClipRRect(
    borderRadius: BorderRadius.circular(6),
    child: TweenAnimationBuilder<double>(
      tween: Tween(begin: 0, end: value.clamp(0, 1)),
      duration: const Duration(milliseconds: 700),
      curve: Curves.easeOutCubic,
      builder: (_, v, _) => LinearProgressIndicator(
        value: v,
        minHeight: 8,
        backgroundColor: hfMist,
        color: color,
      ),
    ),
  );
}

class PTile extends StatelessWidget {
  const PTile(this.icon, this.label, this.value, {super.key});

  final IconData icon;
  final String label, value;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: 8),
    child: PCard(
      padding: const EdgeInsets.all(12),
      child: Row(
        children: [
          Container(
            width: 36,
            height: 36,
            decoration: BoxDecoration(
              color: hfMist,
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(icon, size: 19, color: hfAction),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Text(
              label,
              style: const TextStyle(fontWeight: FontWeight.w700, color: hfInk),
            ),
          ),
          Text(
            value,
            style: const TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 12,
              color: hfAction,
            ),
          ),
        ],
      ),
    ),
  );
}

class Medal extends StatelessWidget {
  const Medal({super.key, required this.badge, this.size = 72});

  final BadgeData badge;
  final double size;

  @override
  Widget build(BuildContext context) => Container(
    width: size,
    height: size,
    alignment: Alignment.center,
    decoration: BoxDecoration(
      shape: BoxShape.circle,
      color: badge.obtained ? hfSand : hfMist,
      border: Border.all(
        color: badge.obtained ? const Color(0xFFE3CF9E) : hfLine,
        width: 2,
      ),
    ),
    child: badge.obtained
        ? Text(
            '${badge.threshold}',
            style: TextStyle(
              fontSize: size * .42,
              fontFamily: 'serif',
              color: hfBrown,
            ),
          )
        : Icon(Icons.lock_outline, size: size * .38, color: hfMuted),
  );
}

Future<void> showBadgeReward(BuildContext context, List<BadgeData> badges) {
  return showDialog<void>(
    context: context,
    builder: (dialog) => AlertDialog(
      backgroundColor: Colors.white,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(24)),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const SizedBox(height: 8),
          Text(
            badges.length > 1 ? 'Nouveaux badges !' : 'Nouveau badge !',
            style: const TextStyle(
              fontSize: 22,
              fontWeight: FontWeight.w800,
              color: hfInk,
            ),
          ),
          const SizedBox(height: 16),
          for (final b in badges) ...[
            Medal(badge: b, size: 84),
            const SizedBox(height: 8),
            Text(
              b.label,
              textAlign: TextAlign.center,
              style: const TextStyle(fontWeight: FontWeight.w700, color: hfInk),
            ),
            Text(
              b.description,
              textAlign: TextAlign.center,
              style: const TextStyle(fontSize: 12, color: hfMuted),
            ),
            const SizedBox(height: 12),
          ],
        ],
      ),
      actions: [
        FilledButton(
          style: FilledButton.styleFrom(backgroundColor: hfAction),
          onPressed: () => Navigator.pop(dialog),
          child: const Text('Super !'),
        ),
      ],
    ),
  );
}

/// Graphique en barres (taux par jour ou par tranche), grille pointillée 0 / 50 / 100.
class RateChart extends StatelessWidget {
  const RateChart(this.bars, {super.key});

  final List<BarData> bars;

  @override
  Widget build(BuildContext context) {
    final today = DateTime.now();
    final day = DateTime(today.year, today.month, today.day);
    var highlight = bars.lastIndexWhere(
      (b) => !b.from.isAfter(day) && !b.to.isBefore(day),
    );
    if (highlight < 0) highlight = bars.lastIndexWhere((b) => b.rate != null);
    return Column(
      children: [
        SizedBox(
          height: 112,
          child: Row(
            children: [
              SizedBox(
                width: 28,
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: const [
                    Text('100', style: TextStyle(fontSize: 10, color: hfMuted)),
                    Text('50', style: TextStyle(fontSize: 10, color: hfMuted)),
                    Text('0', style: TextStyle(fontSize: 10, color: hfMuted)),
                  ],
                ),
              ),
              Expanded(
                child: Stack(
                  children: [
                    Positioned.fill(child: CustomPaint(painter: _Grid())),
                    Row(
                      children: [
                        for (final (i, b) in bars.indexed)
                          Expanded(
                            child: Semantics(
                              label:
                                  '${b.label} : ${b.rate == null ? 'aucune donnée' : '${b.rate} %'}',
                              child: ExcludeSemantics(
                                child: Align(
                                  alignment: Alignment.bottomCenter,
                                  child: TweenAnimationBuilder<double>(
                                    tween: Tween(
                                      begin: 0,
                                      end: (b.rate ?? 0) / 100,
                                    ),
                                    duration: const Duration(milliseconds: 700),
                                    curve: Curves.easeOutCubic,
                                    builder: (_, t, _) => Container(
                                      height: 6 + 106 * t,
                                      margin: const EdgeInsets.symmetric(
                                        horizontal: 4,
                                      ),
                                      decoration: BoxDecoration(
                                        borderRadius: BorderRadius.circular(8),
                                        gradient: b.rate == null
                                            ? null
                                            : LinearGradient(
                                                begin: Alignment.topCenter,
                                                end: Alignment.bottomCenter,
                                                colors: i == highlight
                                                    ? const [hfAction, hfInk]
                                                    : const [
                                                        hfSky,
                                                        Color(0xFFD3E4E8),
                                                      ],
                                              ),
                                        color: b.rate == null ? hfLine : null,
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                            ),
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            const SizedBox(width: 28),
            for (final b in bars)
              Expanded(
                child: Center(
                  child: Text(
                    b.label,
                    style: const TextStyle(fontSize: 10, color: hfMuted),
                  ),
                ),
              ),
          ],
        ),
      ],
    );
  }
}

class _Grid extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = hfLine
      ..strokeWidth = 1;
    for (final f in [0.0, .5, 1.0]) {
      final y = (size.height - 1) * (1 - f);
      for (double x = 0; x < size.width; x += 8) {
        canvas.drawLine(
          Offset(x, y),
          Offset(math.min(x + 4, size.width), y),
          paint,
        );
      }
    }
  }

  @override
  bool shouldRepaint(_) => false;
}
