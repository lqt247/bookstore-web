-- V6: voucher mẫu khớp với frontend (BOOK10: giảm 10% đơn từ 200.000đ, WELCOME5: giảm 5%).
INSERT INTO vouchers (code, description, discount_type, discount_value, min_order, max_discount, usage_limit, active) VALUES
  ('BOOK10',   'Giảm 10% cho đơn từ 200.000đ (tối đa 50.000đ)', 'PERCENT', 10, 200000, 50000, NULL, TRUE),
  ('WELCOME5', 'Giảm 5% cho mọi đơn (tối đa 30.000đ)',          'PERCENT', 5,  0,      30000, NULL, TRUE);
