import 'package:geolocator/geolocator.dart';

typedef PatientLocation = ({double latitude, double longitude});

/// The phone's current position, used only to show how far clinics are.
/// Returns null when location is off, permission is refused or no fix
/// arrives in time, so callers simply show no distances.
Future<PatientLocation?> currentPatientLocation() async {
  try {
    if (!await Geolocator.isLocationServiceEnabled()) return null;
    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied ||
        permission == LocationPermission.deniedForever) {
      return null;
    }
    // A recent position is accurate enough for clinic distances and avoids
    // keeping the doctor list waiting for a fresh fix. Without one, only a
    // high-accuracy request switches GPS on; a lower one gets no position on
    // a phone with no Wi-Fi or mobile positioning, such as the emulator.
    final position = await Geolocator.getLastKnownPosition() ??
        await Geolocator.getCurrentPosition(
          locationSettings: const LocationSettings(
            accuracy: LocationAccuracy.high,
            timeLimit: Duration(seconds: 5),
          ),
        );
    return (latitude: position.latitude, longitude: position.longitude);
  } catch (_) {
    return null;
  }
}
