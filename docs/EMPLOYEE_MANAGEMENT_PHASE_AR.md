# مرحلة إدارة الموظفين السحابية — بقالتي

هذه المرحلة تضيف واجهة خلفية لإدارة دورة حياة حسابات الموظفين، وتبقى مستقلة عن ترخيص التطبيق التجاري.

## ما تضيفه

- `manage-employee` Edge Function: عرض أعضاء المنشأة، إيقاف موظف، إعادة تفعيله، وتغيير دوره.
- `manage_organization_member` SQL RPC: ينفذ تعديل العضوية وسجل التدقيق في معاملة PostgreSQL واحدة.
- حماية منع المدير من إدارة مدير آخر أو منح دور المدير، ومنع تعديل حساب المالك أو الحساب الذاتي.
- سجل التدقيق يسجل الدور السابق والجديد وحالة الحساب قبل وبعد العملية.
- لا يُرسل مفتاح `service_role` إلى Android؛ تستخدمه Edge Function من أسرار Supabase فقط.

## النشر على Supabase

من مجلد المشروع بعد تسجيل الدخول إلى Supabase CLI وربط المشروع:

```bash
supabase login
supabase link --project-ref qssrzsripjfwijbmhldf
supabase db push
supabase functions deploy manage-employee
```

يجب أن تكون الترحيلات السابقة منشورة أولاً وبالترتيب:

1. `202612120001_baqalati_cloud_foundation.sql`
2. `202612130001_cloud_security_hardening.sql`
3. `202612130002_employee_lifecycle.sql`

إذا كانت الترحيلات الأولى موجودة بالفعل في قاعدة البيانات، يتولى `supabase db push` مقارنة سجل الترحيلات وتطبيق غير المنشور منها. لا تستخدم `db reset` على قاعدة بيانات حقيقية.

## استدعاء الوظيفة

كل الطلبات `POST` مع ترويسة `Authorization: Bearer <access_token>`.

- قائمة الموظفين: `{"action":"LIST"}`
- إيقاف: `{"action":"SUSPEND","user_id":"<uuid>"}`
- إعادة تفعيل: `{"action":"REACTIVATE","user_id":"<uuid>"}`
- تغيير الدور: `{"action":"CHANGE_ROLE","user_id":"<uuid>","role":"ACCOUNTANT"}`

الأدوار المدعومة: `MANAGER`, `ACCOUNTANT`, `CASHIER`, `INVENTORY`, `VIEWER`. لا يمكن إنشاء دور `OWNER` عبر هذه الوظيفة.

## حدود المرحلة

هذه إضافة خلفية (Edge Function + SQL)، وليست شاشة إدارة موظفين في Android. كما أنها لا تضيف بعد جلسة دخول Android أو المزامنة ثنائية الاتجاه؛ لا يجوز اعتبار تعدد الهواتف مفعلاً حتى إضافة عميل المزامنة واختباره على أجهزة متعددة.
