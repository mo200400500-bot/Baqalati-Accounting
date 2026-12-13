بقالتي 0.9.1-alpha - تأسيس الخادم المركزي

محتويات الحزمة:
- تحديث BaqalatiDatabase.kt إلى schema 11 مع snapshots في sync_outbox.
- تحديث app/build.gradle.kts إلى versionCode 14 / 0.9.1-alpha.
- Supabase migration: organizations, members, devices, sync_entities, sync_events وRPCs.
- Edge Functions لإنشاء الموظف والدخول باسم المستخدم.
- دليل الإعداد العربي.

طبّق الملفات على المشروع الحالي فقط بعد أخذ نسخة احتياطية. لا تنشر service_role key داخل التطبيق. هذا التحديث لا يفعّل المزامنة النهائية على الهواتف قبل إعداد مشروع Supabase وإكمال خريطة UUID للعلاقات المحلية.

- ترحيل أمني إضافي مقترح: supabase/migrations/202612130001_cloud_security_hardening.sql (يطبق بعد الترحيل الأساسي).
- لا تزال مزامنة Android الفعلية غير مفعلة؛ يلزم تنفيذ عميل المصادقة والمزامنة وخريطة UUID للعلاقات قبل الاستخدام على عدة هواتف.
- تقرير مراجعة المصدر: docs/REVIEW_0.9.1_AR.md
