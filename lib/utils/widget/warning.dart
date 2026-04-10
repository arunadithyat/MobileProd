import 'package:flutter/material.dart';

class Warning extends StatelessWidget {
  final String message;

  const Warning(context, {super.key, required this.message, required type});

  @override
  Widget build(BuildContext context) {
    return SizedBox.shrink(); // Return an empty widget
  }

  static show(BuildContext context, String message, String type) {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!context.mounted) return;

      final messenger = ScaffoldMessenger.maybeOf(context);
      if (messenger == null) return;

      final backgroundColor =
          type == "Warning"
              ? Colors.orange
              : type == "Error"
              ? Colors.red
              : type == "Success"
              ? Colors.green
              : Colors.blue;

      final icon =
          (type == "Warning" || type == 'Error')
              ? const Icon(Icons.warning, color: Colors.white)
              : const Icon(Icons.done, color: Colors.white);

      messenger
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            behavior: SnackBarBehavior.floating,
            backgroundColor: backgroundColor,
            duration: const Duration(seconds: 5),
            content: Row(
              children: [
                icon,
                const SizedBox(width: 12),
                Expanded(child: Text(message)),
              ],
            ),
          ),
        );
    });
  }
}
