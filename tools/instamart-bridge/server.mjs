import http from "node:http";
import { rm } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { StdioClientTransport } from "@modelcontextprotocol/sdk/client/stdio.js";

const port = Number(process.env.PORT || 8787);
const swiggyEndpoint = process.env.SWIGGY_MCP_URL || "https://mcp.swiggy.com/im";
const authDirectory = fileURLToPath(new URL("./.mcp-auth/", import.meta.url));
let clientPromise;

function connect() {
  if (!clientPromise) {
    clientPromise = (async () => {
      const transport = new StdioClientTransport({
        command: process.execPath,
        args: ["node_modules/mcp-remote/dist/proxy.js", swiggyEndpoint],
        stderr: "inherit",
        env: { ...process.env, MCP_REMOTE_CONFIG_DIR: authDirectory },
      });
      const client = new Client({ name: "simmr-local-instamart", version: "0.1.0" });
      await client.connect(transport);
      return client;
    })().catch((error) => {
      clientPromise = undefined;
      throw error;
    });
  }
  return clientPromise;
}

async function logout() {
  const activeClientPromise = clientPromise;
  clientPromise = undefined;
  if (activeClientPromise) {
    const client = await activeClientPromise.catch(() => null);
    await client?.close().catch(() => undefined);
  }
  await rm(authDirectory, { recursive: true, force: true });
}

async function callTool(name, args = {}) {
  const client = await connect();
  const result = await client.callTool({ name, arguments: args });
  if (result.isError) throw new Error(textFrom(result) || `${name} failed`);
  const payload = result.structuredContent ?? parseTextPayload(result);
  if (payload?.success === false) throw new Error(payload.error?.message || payload.message || `${name} failed`);
  return payload?.data ?? payload ?? {};
}

function textFrom(result) {
  return (result.content || []).filter((part) => part.type === "text").map((part) => part.text).join("\n");
}

function parseTextPayload(result) {
  const text = textFrom(result);
  if (!text) return {};
  try { return JSON.parse(text); } catch { return { message: text }; }
}

function arrayAt(value, names) {
  if (Array.isArray(value)) return value;
  if (!value || typeof value !== "object") return [];
  for (const name of names) if (Array.isArray(value[name])) return value[name];
  for (const child of Object.values(value)) {
    const found = arrayAt(child, names);
    if (found.length) return found;
  }
  return [];
}

function addressView(address) {
  const details = address.address || address.addressDetails || {};
  const displayAddress = address.addressLine || address.displayAddress || address.formattedAddress || details.addressLine ||
    details.formattedAddress || [details.flatNo, details.addressLine1, details.addressLine2, details.landmark, details.city]
      .filter(Boolean).join(", ");
  return {
    id: String(address.id || address.addressId || address._id || ""),
    label: address.addressTag || address.addressCategory || address.label || address.type || address.name || "Saved address",
    displayAddress: displayAddress || address.label || "Saved address",
  };
}

async function getAllAddresses() {
  const addresses = [];
  for (let page = 1; page <= 50; page += 1) {
    const data = await callTool("get_addresses", { page, pageSize: 10 });
    const pageAddresses = arrayAt(data, ["addresses"]);
    addresses.push(...pageAddresses);
    const pagination = data.pagination || {};
    const hasMore = pagination.hasMore === true ||
      (Number(pagination.totalPages) > 0 && page < Number(pagination.totalPages));
    if (!hasMore || pageAddresses.length === 0) break;
  }
  const unique = new Map();
  for (const address of addresses) {
    const id = String(address.id || address.addressId || address._id || "");
    if (id && !unique.has(id)) unique.set(id, address);
  }
  return [...unique.values()];
}

function variantViews(searchData) {
  const products = [
    ...arrayAt(searchData, ["products"]),
    ...arrayAt(searchData, ["similarProducts"]),
  ];
  const seen = new Set();
  return products.flatMap((product) => {
    const variants = product.variations || product.variants || [];
    return variants.filter((variant) =>
      variant.spinId && product.inStock !== false && product.isAvail !== false &&
      variant.available !== false && variant.inStock !== false && variant.isInStockAndAvailable !== false)
      .map((variant) => {
        const spinId = String(variant.spinId);
        if (seen.has(spinId)) return null;
        seen.add(spinId);
        const offerPrice = variant.price?.offerPrice ?? variant.price?.finalPrice ?? variant.sellingPrice;
        const mrp = variant.price?.mrp;
        const priceLabel = offerPrice != null
          ? `₹${offerPrice}${mrp != null && mrp > offerPrice ? ` (MRP ₹${mrp})` : ""}`
          : (mrp != null ? `₹${mrp}` : "");
        return {
          spinId,
          productName: variant.displayName || product.displayName || product.name || product.title || variant.name || "Instamart item",
          brand: variant.brandName || product.brand || "",
          description: variant.quantityDescription || variant.quantity || variant.packSize || variant.name || "Available on Instamart",
          priceLabel,
          imageUrl: variant.imageUrl || product.imageUrl || "",
          ratingLabel: variant.rating?.value
            ? `${variant.rating.value} ★${variant.rating.count ? ` (${variant.rating.count})` : ""}`
            : "",
          badgeLabel: product.badges?.map((badge) => badge.text).filter(Boolean).join(" · ") || "",
          maxQuantity: Number(variant.maxQuantity || 20),
        };
      }).filter(Boolean);
  });
}

function currentCartItems(cartData) {
  return arrayAt(cartData, ["items", "cartItems"]).map((item) => ({
    spinId: String(item.spinId || item.variant?.spinId || item.product?.spinId || ""),
    quantity: Number(item.quantity || item.count || 1),
  })).filter((item) => item.spinId);
}

function cartItemViews(cartData) {
  return arrayAt(cartData, ["items", "cartItems"]).map((item) => ({
    spinId: String(item.spinId || item.variant?.spinId || item.product?.spinId || ""),
    quantity: Number(item.quantity || item.count || 0),
    maxQuantity: Number(item.maxQuantity || 20),
  })).filter((item) => item.spinId && item.quantity > 0);
}

function moneyLabel(value) {
  if (value == null || value === "") return "";
  if (typeof value === "string" && (value.includes("₹") || value.toUpperCase() === "FREE")) return value;
  const amount = Number(value);
  return Number.isFinite(amount) ? `₹${amount}` : String(value);
}

function cartView(cartData) {
  const address = cartData.selectedAddressDetails || {};
  const items = arrayAt(cartData, ["items", "cartItems"]).map((item) => {
    const quantity = Number(item.quantity || item.count || 0);
    const unitPrice = Number(item.discountedFinalPrice ?? item.finalPrice ?? item.price ?? item.mrp ?? 0);
    return {
      spinId: String(item.spinId || item.variant?.spinId || item.product?.spinId || ""),
      itemName: item.itemName || item.displayName || item.name || "Instamart item",
      quantity,
      available: item.isInStockAndAvailable !== false,
      mrpLabel: moneyLabel(item.mrp),
      unitPriceLabel: moneyLabel(unitPrice),
      totalPriceLabel: moneyLabel(unitPrice * quantity),
      imageUrl: item.imageUrl || "",
      maxQuantity: Number(item.maxQuantity || 20),
      maxQuantityMessage: item.maxQuantityMessage || "",
    };
  }).filter((item) => item.spinId && item.quantity > 0);
  const breakdown = cartData.billBreakdown || {};
  return {
    selectedAddressId: String(cartData.selectedAddress || address.id || ""),
    addressLabel: address.annotation || address.category || address.addressCategory || "Delivery address",
    displayAddress: address.address || address.formattedAddress || "",
    cartTotalAmount: cartData.cartTotalAmount || breakdown.toPay?.value || "",
    items,
    billLines: arrayAt(breakdown, ["lineItems"]).map((line) => ({
      label: String(line.label || "Charge"),
      value: String(line.value ?? ""),
    })),
    toPayLabel: breakdown.toPay?.label || "To Pay",
    toPayValue: breakdown.toPay?.value || cartData.cartTotalAmount || "",
    membershipLabel: cartData.superData?.userStatus === "SUPER"
      ? `Swiggy One ${cartData.superData?.offering || ""}`.trim()
      : "",
    cartId: cartData.cartId || "",
  };
}

function paymentOptionsView(data) {
  const methods = arrayAt(data, ["allMethods"]).map((method) => ({
    id: String(method.id || method.name || ""),
    groupName: method.groupName || method.raw?.groupName || "Payment",
    displayName: method.displayName || method.label || method.raw?.display_name || "Payment method",
    iconUrl: method.iconUrl || "",
    kind: method.id === "PayWithQR" ? "qr" :
      (method.groupName === "COD" || method.raw?.payment_code === "Cash" ? "cash" : "intent"),
    enabled: method.enabled !== false,
  })).filter((method) => method.id);
  return {
    methods,
    paymentAmount: moneyLabel(data.paymentAmount),
    placeOrderToolName: data.placeOrderToolName || "checkout",
  };
}

function readJson(request) {
  return new Promise((resolve, reject) => {
    let raw = "";
    request.on("data", (chunk) => {
      raw += chunk;
      if (raw.length > 100_000) reject(new Error("Request is too large"));
    });
    request.on("end", () => {
      try { resolve(raw ? JSON.parse(raw) : {}); } catch { reject(new Error("Invalid JSON")); }
    });
    request.on("error", reject);
  });
}

function send(response, status, value) {
  response.writeHead(status, { "Content-Type": "application/json", "Access-Control-Allow-Origin": "*" });
  response.end(JSON.stringify(value));
}

const server = http.createServer(async (request, response) => {
  try {
    if (request.method === "GET" && request.url === "/health") {
      send(response, 200, { ok: true });
      return;
    }
    if (request.method === "GET" && request.url === "/api/addresses") {
      const addresses = (await getAllAddresses()).map(addressView).filter((address) => address.id);
      send(response, 200, { addresses });
      return;
    }
    if (request.method === "POST" && request.url === "/api/search") {
      const body = await readJson(request);
      if (!body.addressId || !body.query) throw new Error("addressId and query are required");
      const data = await callTool("search_products", { addressId: body.addressId, query: body.query });
      send(response, 200, { variants: variantViews(data) });
      return;
    }
    if (request.method === "GET" && request.url === "/api/cart") {
      const cart = await callTool("get_cart");
      send(response, 200, cartView(cart));
      return;
    }
    if (request.method === "GET" && request.url === "/api/payment-options") {
      const options = await callTool("get_payment_options");
      send(response, 200, paymentOptionsView(options));
      return;
    }
    if (request.method === "POST" && request.url === "/api/cart/items") {
      const body = await readJson(request);
      if (!body.addressId || !body.spinId) throw new Error("addressId and spinId are required");
      const cart = await callTool("get_cart");
      const items = currentCartItems(cart);
      const existing = items.find((item) => item.spinId === String(body.spinId));
      const targetQuantity = Math.max(0, Number(body.targetQuantity ?? ((existing?.quantity || 0) + 1)));
      if (existing && targetQuantity === 0) items.splice(items.indexOf(existing), 1);
      else if (existing) existing.quantity = targetQuantity;
      else if (targetQuantity > 0) items.push({ spinId: String(body.spinId), quantity: targetQuantity });
      if (items.length === 0) {
        await callTool("clear_cart");
      } else {
        await callTool("update_cart", { selectedAddressId: body.addressId, items });
      }
      const verifiedCart = await callTool("get_cart");
      const verifiedQuantity = currentCartItems(verifiedCart)
        .find((item) => item.spinId === String(body.spinId))?.quantity || 0;
      if (verifiedQuantity !== targetQuantity) {
        throw new Error(
          `Swiggy did not persist the cart update (requested ${targetQuantity}, cart has ${verifiedQuantity}).`,
        );
      }
      send(response, 200, {
        success: true,
        quantity: verifiedQuantity,
        cart: cartView(verifiedCart),
      });
      return;
    }
    if (request.method === "POST" && request.url === "/api/logout") {
      await logout();
      send(response, 200, { success: true });
      return;
    }
    send(response, 404, { error: "Not found" });
  } catch (error) {
    console.error(error);
    send(response, 502, { error: error instanceof Error ? error.message : String(error) });
  }
});

server.listen(port, "0.0.0.0", () => {
  console.log(`Simmr Instamart bridge listening on http://localhost:${port}`);
  console.log("The first Instamart request opens Swiggy OAuth in your browser.");
});
