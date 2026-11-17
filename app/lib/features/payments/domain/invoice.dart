class InvoiceLineItem {
  const InvoiceLineItem({
    required this.description,
    required this.detail,
    required this.quantity,
    required this.unitPrice,
    required this.lineTotal,
  });

  factory InvoiceLineItem.fromJson(Map<String, dynamic> json) =>
      InvoiceLineItem(
        description: json['description'] as String,
        detail: json['detail'] as String?,
        quantity: (json['quantity'] as num).toInt(),
        unitPrice: (json['unitPrice'] as num).toDouble(),
        lineTotal: (json['lineTotal'] as num).toDouble(),
      );

  final String description;
  final String? detail;
  final int quantity;
  final double unitPrice;
  final double lineTotal;
}

class Invoice {
  const Invoice({
    required this.id,
    required this.invoiceNumber,
    required this.clinicName,
    required this.doctorName,
    required this.visitDate,
    required this.diagnosis,
    required this.lineItems,
    required this.totalAmount,
    required this.currency,
    required this.status,
    required this.createdAt,
    this.paymentMethod,
    this.paidAt,
    this.medicalReportReady = false,
  });

  factory Invoice.fromJson(Map<String, dynamic> json) => Invoice(
        id: json['id'] as String,
        invoiceNumber: json['invoiceNumber'] as String,
        clinicName: json['clinicName'] as String,
        doctorName: json['doctorName'] as String,
        visitDate: DateTime.parse(json['visitDate'] as String),
        diagnosis: json['diagnosis'] as String,
        lineItems: (json['lineItems'] as List<dynamic>)
            .map((item) =>
                InvoiceLineItem.fromJson(item as Map<String, dynamic>))
            .toList(),
        totalAmount: (json['totalAmount'] as num).toDouble(),
        currency: json['currency'] as String,
        status: json['status'] as String,
        createdAt: DateTime.parse(json['createdAt'] as String),
        paymentMethod: json['paymentMethod'] as String?,
        paidAt: json['paidAt'] == null
            ? null
            : DateTime.parse(json['paidAt'] as String).toLocal(),
        medicalReportReady: json['medicalReportReady'] as bool? ?? false,
      );

  final String id;
  final String invoiceNumber;
  final String clinicName;
  final String doctorName;
  final DateTime visitDate;
  final String diagnosis;
  final List<InvoiceLineItem> lineItems;
  final double totalAmount;
  final String currency;
  final String status;
  final DateTime createdAt;
  final String? paymentMethod;
  final DateTime? paidAt;

  /// The insurance claim also needs the doctor's medical report for the visit.
  final bool medicalReportReady;

  bool get isPaid => status == 'PAID';

  String get paymentMethodLabel => switch (paymentMethod) {
        'STRIPE' => 'Paid online',
        'COUNTER' => 'Paid at clinic counter',
        _ => 'Unpaid',
      };
}

String formatRinggit(double amount) => 'RM ${amount.toStringAsFixed(2)}';

const _months = [
  'Jan',
  'Feb',
  'Mar',
  'Apr',
  'May',
  'Jun',
  'Jul',
  'Aug',
  'Sep',
  'Oct',
  'Nov',
  'Dec',
];

String formatInvoiceDate(DateTime date) =>
    '${date.day} ${_months[date.month - 1]} ${date.year}';

const _fullMonths = [
  'January',
  'February',
  'March',
  'April',
  'May',
  'June',
  'July',
  'August',
  'September',
  'October',
  'November',
  'December',
];

String formatInvoiceMonth(DateTime date) =>
    '${_fullMonths[date.month - 1]} ${date.year}';
