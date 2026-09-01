import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/features/auth/presentation/login_screen.dart';
import 'package:patient_app/features/auth/presentation/register_screen.dart';
import 'package:patient_app/features/home/presentation/home_screen.dart';
import 'package:patient_app/features/chatbot/presentation/chat_screen.dart';
import 'package:patient_app/features/booking/presentation/booking_screen.dart';
import 'package:patient_app/features/payments/presentation/payment_screen.dart';

final GoRouter appRouter = GoRouter(
  initialLocation: '/login',
  routes: <RouteBase>[
    GoRoute(
      path: '/login',
      builder: (BuildContext context, GoRouterState state) {
        return const LoginScreen();
      },
    ),
    GoRoute(
      path: '/register',
      builder: (BuildContext context, GoRouterState state) {
        return const RegisterScreen();
      },
    ),
    GoRoute(
      path: '/home',
      builder: (BuildContext context, GoRouterState state) {
        return const HomeScreen();
      },
    ),
    GoRoute(
      path: '/chat',
      builder: (BuildContext context, GoRouterState state) {
        return const ChatScreen();
      },
    ),
    GoRoute(
      path: '/book',
      builder: (BuildContext context, GoRouterState state) {
        return const BookingScreen();
      },
    ),
    GoRoute(
      path: '/payments',
      builder: (BuildContext context, GoRouterState state) {
        return const PaymentScreen();
      },
    ),
  ],
);
