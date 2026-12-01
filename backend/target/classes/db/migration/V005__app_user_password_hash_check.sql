-- Every stored hash must name its algorithm, e.g. {bcrypt}$2a$12$...  (DelegatingPasswordEncoder needs it).
-- AppUser.requireHash enforces this in Java; this constraint also covers anything that writes SQL directly
-- (manual fixes, imports, scripts).
ALTER TABLE app_user WITH CHECK ADD CONSTRAINT ck_app_user_password_hash_prefix
    CHECK (password_hash LIKE '{%}_%');