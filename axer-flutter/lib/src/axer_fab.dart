import 'package:flutter/widgets.dart';

import 'axer.dart';

/// The app's content with a floating button over it that opens Axer. The button can be dragged.
///
/// ```dart
/// MaterialApp(builder: (context, child) => AxerFab(child: child!))
/// ```
///
/// In profile and release builds this is just the content.
class AxerFab extends StatefulWidget {
  const AxerFab({super.key, required this.child, this.isVisible = true});

  final Widget child;
  final bool isVisible;

  @override
  State<AxerFab> createState() => _AxerFabState();
}

class _AxerFabState extends State<AxerFab> {
  static const _size = 56.0;
  static const _margin = 8.0;

  // A share of the free space, from 0 to 1, so a button at an edge stays there when the screen rotates.
  Offset _position = const Offset(1, 0.28);

  static double _move(double share, double distance, double range) =>
      range > 0 ? (share + distance / range).clamp(0, 1) : share;

  @override
  Widget build(BuildContext context) {
    if (!Axer.isEnabled) return widget.child;
    final insets = (MediaQuery.maybePaddingOf(context) ?? EdgeInsets.zero) + const EdgeInsets.all(_margin);
    return Stack(
      textDirection: TextDirection.ltr,
      fit: StackFit.passthrough,
      children: [
        widget.child,
        if (widget.isVisible)
          Positioned.fill(
            child: LayoutBuilder(
              builder: (context, constraints) {
                final width = constraints.maxWidth - insets.horizontal - _size;
                final height = constraints.maxHeight - insets.vertical - _size;
                return Stack(
                  textDirection: TextDirection.ltr,
                  children: [
                    Positioned(
                      left: insets.left + _position.dx * (width > 0 ? width : 0),
                      top: insets.top + _position.dy * (height > 0 ? height : 0),
                      width: _size,
                      height: _size,
                      child: GestureDetector(
                        onTap: Axer.open,
                        onPanUpdate: (details) => setState(() {
                          _position = Offset(
                            _move(_position.dx, details.delta.dx, width),
                            _move(_position.dy, details.delta.dy, height),
                          );
                        }),
                        child: Semantics(
                          container: true,
                          button: true,
                          label: 'Open Axer',
                          textDirection: TextDirection.ltr,
                          child: Image.asset('assets/logo.png', package: 'axer_flutter', excludeFromSemantics: true),
                        ),
                      ),
                    ),
                  ],
                );
              },
            ),
          ),
      ],
    );
  }
}
