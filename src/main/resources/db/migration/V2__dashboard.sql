CREATE INDEX ix_orders_created ON orders (created_at DESC, id DESC);
CREATE INDEX ix_products_stock ON products (stock_quantity, id);
