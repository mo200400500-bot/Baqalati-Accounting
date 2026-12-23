# ربط الحساب السحابي — المرحلة 0.9.2

تضيف هذه المرحلة إلى تطبيق Android:
- تسجيل الدخول باسم المستخدم وكلمة المرور عبر Edge Function `sign-in-username`.
- تخزين access/refresh tokens مشفرة بمفتاح AES-GCM محفوظ في Android Keystore.
- اكتشاف عضوية المستخدم في منشأته، أو إنشاء منشأة لحساب المالك الذي لا يملك عضوية.
- تسجيل معرّف الجهاز عبر RPC `register_device`.
- حفظ organization UUID في جدول `organization_profile` المحلي ليتم تضمينه في أحداث outbox اللاحقة.
- مدخل "الحساب السحابي والموظفون" في مركز الإعدادات.

## إعداد بناء التطبيق
أضف GitHub Actions Secret باسم `SUPABASE_ANON_KEY` بقيمة مفتاح `anon public` القديم بصيغة JWT من إعدادات API Keys في Supabase. يلزم أن يكون JWT لأن Edge Function `sign-in-username` تعمل مع `verify_jwt`. لا تستخدم `sb_publishable_...` في هذا الإصدار، ولا تستخدم `service_role` أو أي secret key في Android.
Workflow Android يمرر السر إلى Gradle كـ `-PSUPABASE_ANON_KEY=...` ويولّد `BuildConfig.SUPABASE_ANON_KEY`.

## ما لا تدعيه هذه المرحلة
هذه ليست بعد مزامنة محاسبية ثنائية الاتجاه. لا يتم رفع outbox ولا تنزيل أحداث إلى SQLite؛ لم تُحل بعد خريطة علاقات INTEGER/UUID، ولا معالجة تعارضات وتطبيق التغييرات مع كتم triggers. لا تُفعّل مزامنة البيانات المالية حتى تنفيذ هذه الطبقات واختبارها.
كما أن إدارة الموظفين من داخل واجهة Android ليست مكتملة في هذه المرحلة؛ API السحابي المنشور موجود لكن شاشة إدارة الموظفين وربط استدعاءاتها تأتي لاحقاً.
