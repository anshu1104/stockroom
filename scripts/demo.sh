#!/bin/sh
# Run against a local instance. Leaves two products and one cancelled order for inspection.
set -eu
base="${API_BASE:-http://localhost:8080/api}"
command -v jq >/dev/null || { echo 'This demo needs jq.' >&2; exit 1; }
tag=$(openssl rand -hex 4)
post() {
    curl -fsS -H 'Content-Type: application/json' -d "$2" "$base/$1"
}
keyboard=$(post products "{\"sku\":\"KB-$tag\",\"name\":\"Keyboard\",\"price\":899.50,\"stockQuantity\":10}" | jq -er .id)
mouse=$(post products "{\"sku\":\"MS-$tag\",\"name\":\"Mouse\",\"price\":299.00,\"stockQuantity\":4}" | jq -er .id)
order=$(post orders "{\"customerId\":42,\"items\":[{\"productId\":$keyboard,\"quantity\":2},{\"productId\":$mouse,\"quantity\":1}]}")
echo "$order" | jq -e 'select(.status == "DRAFT" and .total == 2098)'
id=$(echo "$order" | jq -er .id)
check_stock() {
    curl -fsS "$base/products/$1" | jq -e --argjson expected "$2" 'select(.stockQuantity == $expected) | {sku,stockQuantity}'
}
check_stock "$keyboard" 10
check_stock "$mouse" 4
post "orders/$id/place" '' | jq -e 'select(.status == "PLACED") | {id,status,total}'
check_stock "$keyboard" 8
check_stock "$mouse" 3
post "orders/$id/cancel" '' | jq -e 'select(.status == "CANCELLED") | {id,status,total}'
code=$(curl -sS -X POST -o /dev/null -w '%{http_code}' "$base/orders/$id/cancel")
[ "$code" = 409 ] || { echo "Expected 409 on second cancellation, got $code" >&2; exit 1; }
check_stock "$keyboard" 10
check_stock "$mouse" 4
echo "Order $id passed the demo. The repeat cancellation returned $code."
