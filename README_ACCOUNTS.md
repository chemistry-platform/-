# Accounts & Admin Setup Guide (Supabase)
# دليل إعداد وإدارة الحسابات والمشرف (Supabase)

---

## English Guide

### 1. Create a Free Supabase Project
1. Go to [supabase.com](https://supabase.com) and sign in.
2. Click **New project**.
3. Pick an organization, enter a project name (for example `almakhzanji-accounts`), set a strong database password, choose a close region, and select the **Free** plan.
4. Wait 1–2 minutes until the database is ready.

### 2. Install `supabase/schema.sql`
1. Open your Supabase project dashboard and go to **SQL Editor** in the left sidebar.
2. Click **New query**.
3. Copy the entire contents of `supabase/schema.sql` from this repository and paste it into the editor.
4. Click **Run**. It is safe to run on either a new or existing project (`Success. No rows returned`).
5. This creates:
   - `users`, `admins`, and `sessions` tables with **Row Level Security enabled and zero policies** (so the public anon key can never read or modify tables directly).
   - Secure RPC functions: `register_user`, `sign_in`, `admin_sign_in`, `validate_session`, `sign_out`, `delete_account`, `admin_count_users`, and `admin_list_users`.

### 3. Register the App Owner (Admin) Manually in SQL Editor
Run this **one SQL statement** in Supabase **SQL Editor**, replacing `<OWNER_PHONE_E164>` with your phone in E.164 format (for example `+2010xxxxxxxx`) and `<YOUR_SECRET_ADMIN_CODE>` with your secret admin passcode (never commit your real phone or code anywhere):

```sql
INSERT INTO public.admins (phone_e164, code_hash)
VALUES ('<OWNER_PHONE_E164>', crypt('<YOUR_SECRET_ADMIN_CODE>', gen_salt('bf')))
ON CONFLICT (phone_e164) DO UPDATE SET code_hash = EXCLUDED.code_hash, failed_attempts = 0, locked_until = NULL;
```

### 4. Add Keys to GitHub Secrets (Never Commit Them)
1. In your Supabase dashboard, go to **Project Settings → API** (or **Connect / API Keys**).
2. Copy:
   - **Project URL** (looks like `https://abcdefghijklmno.supabase.co`)
   - **anon public** key (never use `service_role` in the app!)
3. In your GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret**:
   - Create secret `SUPABASE_URL` = your Project URL.
   - Create secret `SUPABASE_ANON_KEY` = your `anon public` key.
4. Trigger a build from **Actions → Build Signed Release APK** (or push to `main`). The workflow injects both secrets into `BuildConfig.SUPABASE_URL` and `BuildConfig.SUPABASE_ANON_KEY`.

### 5. Use the In-App Admin Panel & Block / Unblock Users
1. On the account sign-in screen, tap the Arabic header title **«معجم المخزنجي»** **10 times** within 6 seconds (without pausing longer than 2 seconds) to reveal the hidden **Admin sign in** form, then enter your owner phone number and secret **Admin code**.
2. Open **Settings** and tap **Admin Panel / لوحة الإدارة** (visible only to admin sessions) to open the full-screen Admin Panel: view total registered users, search by phone/name/birth date, switch sort order, page 20 users at a time, and tap any phone number to copy it.
3. To **ban / block** or **unblock** a user, open Supabase Dashboard → **Table Editor → `users`**, change their `status` between `active` and `blocked`, and save.
4. Minor/patch updates keep all signed-in users logged in seamlessly. To require non-admin users to re-authenticate on a breaking release (with their Sign-in details prefilled), increment `APP_MAJOR_VERSION` in `gradle.properties`.

---

## الدليل بالعربية

### ١. إنشاء مشروع Supabase مجاني
1. ادخل إلى [supabase.com](https://supabase.com) وسجّل الدخول.
2. اضغط **New project**.
3. اختر اسم المشروع (مثل `almakhzanji-accounts`)، اكتب كلمة مرور قوية لقاعدة البيانات، اختر أقرب منطقة، واختر الخطة **المجانية (Free)**.
4. انتظر دقيقة أو دقيقتين حتى يصبح المشروع جاهزاً.

### ٢. تشغيل ملف `supabase/schema.sql`
1. من لوحة تحكم Supabase افتح **SQL Editor** من القائمة الجانبية.
2. اضغط **New query**.
3. انسخ محتوى الملف `supabase/schema.sql` بالكامل من المستودع والصقه في المحرر.
4. اضغط **Run** (الملف آمن للتشغيل على مشروع جديد أو قائم بالفعل).
5. يقوم هذا الملف بإنشاء:
   - جداول `users` و `admins` و `sessions` مع تفعيل **RLS بدون أي سياسات وصول مباشر**.
   - الدوال الآمنة عبر RPC: `register_user` و `sign_in` و `admin_sign_in` و `validate_session` و `sign_out` و `delete_account` و `admin_count_users` و `admin_list_users`.

### ٣. إضافة حساب مالك التطبيق (المشرف) يدوياً عبر SQL
نفّذ جملة **SQL التالية مرة واحدة** داخل **SQL Editor** في Supabase مع استبدال `<OWNER_PHONE_E164>` برقم هاتفك بالصيغة الدولية (مثلاً `+2010xxxxxxxx`) واستبدال `<YOUR_SECRET_ADMIN_CODE>` برمزك السري الخاص (لا تضع رقمك الحقيقي أو الرمز السري في الكود أو المستودع أبداً):

```sql
INSERT INTO public.admins (phone_e164, code_hash)
VALUES ('<OWNER_PHONE_E164>', crypt('<YOUR_SECRET_ADMIN_CODE>', gen_salt('bf')))
ON CONFLICT (phone_e164) DO UPDATE SET code_hash = EXCLUDED.code_hash, failed_attempts = 0, locked_until = NULL;
```

### ٤. إضافة المفاتيح إلى GitHub Secrets (لا ترفعها أبداً للكود)
1. من لوحة تحكم Supabase اذهب إلى **Project Settings → API** (أو **API Keys**).
2. انسخ:
   - **Project URL** (مثال: `https://abcdefghijklmno.supabase.co`).
   - مفتاح **anon public** فقط (ممنوع استخدام مفتاح `service_role` داخل التطبيق نهائياً).
3. في مستودع GitHub افتح **Settings → Secrets and variables → Actions → New repository secret**:
   - أضف السر `SUPABASE_URL` بقيمة رابط المشروع.
   - أضف السر `SUPABASE_ANON_KEY` بقيمة مفتاح `anon public`.
4. أعد بناء التطبيق من **Actions** ليتم حقن القيم في `BuildConfig.SUPABASE_URL` و `BuildConfig.SUPABASE_ANON_KEY`.

### ٥. استخدام لوحة الإدارة وحظر أو إلغاء حظر المستخدمين
1. في شاشة الحساب، اضغط على العنوان العربي **«معجم المخزنجي»** **10 مرات متتالية** خلال 6 ثوانٍ (بفاصل لا يتجاوز ثانيتين بين كل ضغطة) لإظهار شاشة **تسجيل دخول المشرف** المخفية، ثم أدخل رقم هاتف المالك وكود المشرف.
2. داخل **الإعدادات (Settings)** اضغط على صف **Admin Panel / لوحة الإدارة** (يظهر لحساب المشرف فقط) لفتح صفحة لوحة الإدارة الكاملة: لعرض إجمالي المستخدمين، والبحث بالاسم أو رقم الهاتف أو سنة/تاريخ الميلاد، والفرز بالأحدث أو بالاسم، والتنقل بين الصفحات (20 مستخدماً في الصفحة)، ونسخ أي رقم هاتف بالضغط عليه.
3. **لحظر أو إلغاء حظر مستخدم**: من لوحة تحكم Supabase افتح **Table Editor → `users`** وغيّر عمود `status` بين `active` و `blocked`.
4. التحديثات الفرعية تحافظ على بقاء المستخدمين مسجّلي الدخول تلقائياً. ولطلب إعادة تسجيل الدخول عند إصدار رئيسي جديد (مع تعبئة بيانات الدخول مسبقاً للمستخدمين)، قم بزيادة `APP_MAJOR_VERSION` في ملف `gradle.properties`.
