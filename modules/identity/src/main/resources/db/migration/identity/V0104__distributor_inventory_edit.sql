-- Distribütör yöneticisi merkez deposuna mal kabul eder ve bayilerinin minimum stok seviyesini belirler;
-- bu yüzden stok sayfasında görüntülemenin ötesinde düzenleme yetkisi gerekir.
update role_page_permission
set level = 'EDIT'
where role_id = 'b0000000-0000-4000-8000-000000000002'
  and page_code = 'INVENTORY_STOCK';
