-- Prevent negative material charges from discounts above 100%.
-- NOT VALID preserves historical rows while enforcing the rule on new writes and updates.
alter table public.reservation_materials
  add constraint reservation_materials_discount_percent_limit
  check (adjustment_type <> 'discount' or adjustment_percent <= 100)
  not valid;
