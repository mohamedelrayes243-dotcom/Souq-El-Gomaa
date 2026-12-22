import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:cloud_firestore/cloud_firestore.dart';

const green = Color(0xFF006B4F);
final db = FirebaseFirestore.instance;
final cart = ValueNotifier<Map<String, CartItem>>({});

class Product {
  final String id, name, image, categoryId, category, description;
  final double price, finalPrice;
  Product(this.id, Map<String, dynamic> d)
      : name = '${d['name'] ?? ''}',
        image = '${d['imageUrl'] ?? d['image'] ?? ''}',
        categoryId = '${d['categoryId'] ?? ''}',
        category = '${d['categoryName'] ?? ''}',
        description = '${d['description'] ?? ''}',
        price = num.tryParse('${d['price']}')?.toDouble() ?? 0,
        finalPrice = _sale(d);

  static double _sale(Map<String, dynamic> d) {
    final price = num.tryParse('${d['price']}')?.toDouble() ?? 0;
    final value = num.tryParse('${d['discountValue']}')?.toDouble() ?? 0;
    DateTime? date(v) => v is Timestamp ? v.toDate() : DateTime.tryParse('${v ?? ''}');
    final now = DateTime.now();
    final start = date(d['discountStartAt']), end = date(d['discountEndAt']);
    if (d['discountActive'] != true || value <= 0 ||
        (start != null && now.isBefore(start)) || (end != null && now.isAfter(end))) {
      return price;
    }
    final f = d['discountType'] == 'fixed' ? price - value : price * (1 - value / 100);
    return (f.clamp(0, price) * 100).round() / 100;
  }
}

class CartItem {
  final Product p;
  final int qty;
  CartItem(this.p, this.qty);
}

void setQty(Product p, int qty) {
  final next = Map.of(cart.value);
  if (qty <= 0) {
    next.remove(p.id);
  } else if (next.containsKey(p.id) || next.length < 30) {
    next[p.id] = CartItem(p, qty.clamp(1, 50));
  }
  cart.value = next;
}

Future<void> restoreCart() async {
  final prefs = await SharedPreferences.getInstance();
  final saved = Map<String, dynamic>.from(jsonDecode(prefs.getString('cart') ?? '{}'));
  for (final e in saved.entries) {
    try {
      final d = await db.collection('products').doc(e.key).get();
      if (d.exists && d.data()!['active'] == true) setQty(Product(d.id, d.data()!), e.value as int);
    } catch (_) {}
  }
  cart.addListener(() => prefs.setString(
      'cart', jsonEncode(cart.value.map((id, i) => MapEntry(id, i.qty)))));
}

double get total => cart.value.values.fold(0, (s, i) => s + i.p.finalPrice * i.qty);

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Firebase.initializeApp(
    options: const FirebaseOptions(
      apiKey: 'AIzaSyA0unzu0q_DXKIdeek-Wy-Ua_hFDRbzbwg',
      appId: '1:541725943499:web:d4e8c81179a96a84791d4e',
      messagingSenderId: '541725943499',
      projectId: 'sharkia-shopping',
    ),
  );
  restoreCart();
  runApp(MaterialApp(
    title: 'سوق الجمعة',
    debugShowCheckedModeBanner: false,
    theme: ThemeData(
      colorScheme: ColorScheme.fromSeed(seedColor: green, primary: green),
      scaffoldBackgroundColor: const Color(0xFFF4F7F5),
      appBarTheme: const AppBarTheme(backgroundColor: green, foregroundColor: Colors.white),
    ),
    builder: (_, child) => Directionality(textDirection: TextDirection.rtl, child: child!),
    home: const Home(),
  ));
}

void open(BuildContext c, Widget w) => Navigator.push(c, MaterialPageRoute(builder: (_) => w));
void toast(BuildContext c, String t) => ScaffoldMessenger.of(c).showSnackBar(SnackBar(content: Text(t)));
Widget picture(String url) => Image.network(url, fit: BoxFit.cover, width: double.infinity,
    errorBuilder: (_, __, ___) => const Icon(Icons.shopping_bag, size: 60, color: green));

class Home extends StatefulWidget {
  const Home({super.key});
  @override
  State<Home> createState() => _HomeState();
}

class _HomeState extends State<Home> {
  final categories = db.collection('categories').where('active', isEqualTo: true).snapshots();
  final products = db.collection('products').where('active', isEqualTo: true).snapshots();
  String category = '', search = '';

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('سوق الجمعة'), actions: [
          IconButton(
              tooltip: 'طلباتي',
              onPressed: () => FirebaseAuth.instance.currentUser == null
                  ? open(context, const LoginPage(toOrder: false))
                  : open(context, const MyOrders()),
              icon: const Icon(Icons.receipt_long)),
          ValueListenableBuilder(
              valueListenable: cart,
              builder: (_, v, __) => IconButton(
                  onPressed: () => open(context, const CartPage()),
                  icon: Badge(isLabelVisible: v.isNotEmpty, label: Text('${v.length}'),
                      child: const Icon(Icons.shopping_cart)))),
        ]),
        body: Column(children: [
          Padding(
              padding: const EdgeInsets.all(8),
              child: TextField(
                  onChanged: (v) => setState(() => search = v.trim()),
                  decoration: const InputDecoration(hintText: 'ابحث عن منتج', prefixIcon: Icon(Icons.search)))),
          SizedBox(
              height: 48,
              child: StreamBuilder(
                  stream: categories,
                  builder: (_, s) => ListView(scrollDirection: Axis.horizontal, children: [
                        chip('', 'الكل'),
                        for (final d in s.data?.docs ?? []) chip(d.id, '${d.data()['name']}'),
                      ]))),
          Expanded(
              child: StreamBuilder(
                  stream: products,
                  builder: (_, s) {
                    if (s.hasError) return const Center(child: Text('تعذر تحميل المنتجات'));
                    if (!s.hasData) return const Center(child: CircularProgressIndicator());
                    final list = s.data!.docs
                        .map((d) => Product(d.id, d.data()))
                        .where((p) => (category.isEmpty || p.categoryId == category) && p.name.contains(search))
                        .toList();
                    return GridView.builder(
                        padding: const EdgeInsets.all(8),
                        gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                            maxCrossAxisExtent: 220, childAspectRatio: .68),
                        itemCount: list.length,
                        itemBuilder: (c, i) => card(c, list[i]));
                  })),
        ]),
      );

  Widget chip(String id, String name) => Padding(
      padding: const EdgeInsets.symmetric(horizontal: 4),
      child: ChoiceChip(label: Text(name), selected: category == id,
          onSelected: (_) => setState(() => category = id)));

  Widget card(BuildContext c, Product p) => Card(
      clipBehavior: Clip.antiAlias,
      child: Column(children: [
        Expanded(child: InkWell(
            onTap: () => showModalBottomSheet(context: c,
                builder: (_) => SingleChildScrollView(padding: const EdgeInsets.all(20),
                    child: Text('${p.name}\n\n${p.description}'))),
            child: picture(p.image))),
        Text(p.name, maxLines: 1, overflow: TextOverflow.ellipsis),
        Text('${p.finalPrice} ج.م', style: const TextStyle(color: green, fontWeight: FontWeight.bold)),
        if (p.finalPrice < p.price)
          Text('${p.price} ج.م', style: const TextStyle(decoration: TextDecoration.lineThrough)),
        TextButton(
            onPressed: () {
              setQty(p, (cart.value[p.id]?.qty ?? 0) + 1);
              toast(c, 'اتضاف للسلة');
            },
            child: const Text('أضف للسلة')),
      ]));
}

class CartPage extends StatelessWidget {
  const CartPage({super.key});
  @override
  Widget build(BuildContext context) => Scaffold(
      appBar: AppBar(title: const Text('السلة')),
      body: ValueListenableBuilder(
          valueListenable: cart,
          builder: (_, v, __) => ListView(padding: const EdgeInsets.all(12), children: [
                for (final i in v.values)
                  ListTile(
                      title: Text(i.p.name),
                      subtitle: Text('${i.p.finalPrice} ج.م × ${i.qty}'),
                      trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                        IconButton(onPressed: () => setQty(i.p, i.qty - 1), icon: const Icon(Icons.remove)),
                        IconButton(onPressed: () => setQty(i.p, i.qty + 1), icon: const Icon(Icons.add)),
                      ])),
                Text(v.isEmpty ? 'السلة فاضية' : 'الإجمالي: ${total.toStringAsFixed(2)} ج.م',
                    textAlign: TextAlign.center),
                if (v.isNotEmpty)
                  FilledButton(
                      onPressed: () => open(context,
                          FirebaseAuth.instance.currentUser == null ? const LoginPage() : const OrderPage()),
                      child: const Text('إتمام الطلب')),
              ])));
}

Widget field(TextEditingController c, String label, {bool secret = false, TextInputType? type}) => Padding(
    padding: const EdgeInsets.only(bottom: 10),
    child: TextField(controller: c, obscureText: secret, keyboardType: type,
        decoration: InputDecoration(labelText: label, border: const OutlineInputBorder())));

class LoginPage extends StatefulWidget {
  final bool toOrder;
  const LoginPage({super.key, this.toOrder = true});
  @override
  State<LoginPage> createState() => _LoginState();
}

class _LoginState extends State<LoginPage> {
  final name = TextEditingController(), email = TextEditingController(), pass = TextEditingController();
  bool register = false, busy = false;

  Future<void> submit() async {
    setState(() => busy = true);
    try {
      final auth = FirebaseAuth.instance;
      if (register) {
        final r = await auth.createUserWithEmailAndPassword(email: email.text.trim(), password: pass.text);
        await r.user!.updateDisplayName(name.text.trim());
        await db.collection('customers').doc(r.user!.uid).set(
            {'name': name.text.trim(), 'email': email.text.trim(), 'createdAt': FieldValue.serverTimestamp()},
            SetOptions(merge: true));
      } else {
        await auth.signInWithEmailAndPassword(email: email.text.trim(), password: pass.text);
      }
      if (!mounted) return;
      toast(context, 'مرحبًا بك');
      Navigator.pushReplacement(context, MaterialPageRoute(builder: (_) => widget.toOrder ? const OrderPage() : const MyOrders()));
    } catch (e) {
      if (mounted) {
        toast(context, 'تعذر الدخول، راجع البيانات والإنترنت');
        setState(() => busy = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
      appBar: AppBar(title: Text(register ? 'إنشاء حساب' : 'تسجيل الدخول')),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        if (register) field(name, 'الاسم'),
        field(email, 'البريد الإلكتروني', type: TextInputType.emailAddress),
        field(pass, 'كلمة المرور', secret: true),
        FilledButton(onPressed: busy ? null : submit, child: Text(register ? 'إنشاء الحساب' : 'دخول')),
        TextButton(
            onPressed: () => setState(() => register = !register),
            child: Text(register ? 'عندي حساب' : 'إنشاء حساب جديد')),
      ]));
}

class OrderPage extends StatefulWidget {
  const OrderPage({super.key});
  @override
  State<OrderPage> createState() => _OrderState();
}

class _OrderState extends State<OrderPage> {
  final f = List.generate(6, (_) => TextEditingController());
  bool busy = false;

  Future<void> send() async {
    final v = f.map((c) => c.text.trim()).toList();
    if (v[0].length < 2 || v[1].length < 8 || v[3].length < 2 || v[4].length < 5 || cart.value.isEmpty) {
      return toast(context, 'كمّل الاسم والموبايل والمدينة والعنوان');
    }
    setState(() => busy = true);
    final user = FirebaseAuth.instance.currentUser!;
    final now = DateTime.now();
    try {
      await db.collection('orders').add({
        'code': 'SH${now.millisecondsSinceEpoch}', 'userId': user.uid, 'customerEmail': user.email ?? '',
        'name': v[0], 'phone': v[1], 'governorate': v[2], 'city': v[3], 'address': v[4], 'landmark': v[5],
        'pay': 'الدفع عند الاستلام', 'subtotal': total, 'coupon': null, 'couponDiscount': 0, 'total': total,
        'items': [
          for (final i in cart.value.values)
            {'id': i.p.id, 'name': i.p.name, 'price': i.p.finalPrice, 'originalPrice': i.p.price,
             'qty': i.qty, 'quantity': i.qty, 'imageUrl': i.p.image, 'category': i.p.category,
             'productDiscount': null}
        ],
        'date': '${now.day}/${now.month}/${now.year}', 'status': 'pending',
        'createdAt': FieldValue.serverTimestamp(),
      });
      cart.value = {};
      if (!mounted) return;
      toast(context, 'تم إرسال طلبك');
      Navigator.popUntil(context, (r) => r.isFirst);
    } catch (e) {
      if (mounted) {
        toast(context, 'تعذر إرسال الطلب');
        setState(() => busy = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
      appBar: AppBar(title: const Text('بيانات التوصيل')),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        field(f[0], 'الاسم'),
        field(f[1], 'الموبايل', type: TextInputType.phone),
        field(f[2], 'المحافظة'),
        field(f[3], 'المدينة'),
        field(f[4], 'العنوان'),
        field(f[5], 'علامة مميزة (اختياري)'),
        FilledButton(onPressed: busy ? null : send, child: const Text('تأكيد الطلب')),
      ]));
}

const statusNames = {
  'pending': 'قيد المراجعة', 'confirmed': 'تم التأكيد', 'preparing': 'جاري التجهيز',
  'shipped': 'في الطريق', 'delivered': 'تم التسليم', 'cancelled': 'ملغي', 'returned': 'مسترجع',
};

class MyOrders extends StatelessWidget {
  const MyOrders({super.key});
  @override
  Widget build(BuildContext context) => Scaffold(
      appBar: AppBar(title: const Text('طلباتي'), actions: [
        IconButton(
            tooltip: 'الرسائل والإشعارات',
            onPressed: () => open(context, const Inbox()),
            icon: const Icon(Icons.notifications)),
        IconButton(
            tooltip: 'تسجيل الخروج',
            onPressed: () async {
              await FirebaseAuth.instance.signOut();
              cart.value = {};
              if (context.mounted) Navigator.pop(context);
            },
            icon: const Icon(Icons.logout)),
      ]),
      body: StreamBuilder(
          stream: db.collection('orders')
              .where('userId', isEqualTo: FirebaseAuth.instance.currentUser?.uid)
              .snapshots(),
          builder: (_, s) {
            if (s.hasError) return const Center(child: Text('تعذر تحميل الطلبات'));
            if (!s.hasData) return const Center(child: CircularProgressIndicator());
            final list = s.data!.docs.map((d) => d.data()).toList()
              ..sort((a, b) => '${b['code']}'.compareTo('${a['code']}'));
            if (list.isEmpty) return const Center(child: Text('لسه مفيش طلبات'));
            return ListView(children: [
              for (final o in list)
                ListTile(
                    title: Text('${o['code']} — ${o['total']} ج.م'),
                    subtitle: Text('${o['date']}'),
                    trailing: Text(statusNames[o['status']] ?? '${o['status']}')),
            ]);
          }));
}

class Inbox extends StatelessWidget {
  const Inbox({super.key});

  Widget list(String collection) => StreamBuilder(
      stream: db.collection(collection)
          .where('userId', isEqualTo: FirebaseAuth.instance.currentUser?.uid)
          .snapshots(),
      builder: (_, s) {
        if (s.hasError) return const Center(child: Text('تعذر التحميل'));
        if (!s.hasData) return const Center(child: CircularProgressIndicator());
        int time(v) => v is Timestamp ? v.millisecondsSinceEpoch : 0;
        final docs = s.data!.docs.toList()
          ..sort((a, b) => time(b.data()['createdAt']).compareTo(time(a.data()['createdAt'])));
        if (docs.isEmpty) return const Center(child: Text('مفيش حاجة لسه'));
        return ListView(children: [
          for (final d in docs)
            ListTile(
                leading: Icon(d.data()['read'] == true ? Icons.drafts : Icons.mark_email_unread, color: green),
                title: Text('${d.data()['title'] ?? ''}'),
                subtitle: Text('${d.data()['body'] ?? ''}\n${d.data()['date'] ?? ''}'),
                onTap: d.data()['read'] == true ? null : () => d.reference.update({'read': true})),
        ]);
      });

  @override
  Widget build(BuildContext context) => DefaultTabController(
      length: 2,
      child: Scaffold(
          appBar: AppBar(
              title: const Text('صندوق الوارد'),
              bottom: const TabBar(
                  labelColor: Colors.white,
                  unselectedLabelColor: Colors.white70,
                  tabs: [Tab(text: 'الإشعارات'), Tab(text: 'الرسائل')])),
          body: TabBarView(children: [list('notifications'), list('messages')])));
}
