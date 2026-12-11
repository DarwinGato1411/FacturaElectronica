<?php
/**
 * Plugin Name: Facturacion Woodmart (Checkout Directo)
 * Description: Envio a SAP B1 y guia Tramaco al confirmar el pago.
 * Version: 4.9
 * Author: RobotGenius
 */

if (!defined('ABSPATH')) exit;

error_log("FACTURACION WOODMART PLUGIN CARGADO");

define('FW_TRAMACO_AUTH_URL', 'https://wsqa.tramaco.com.ec/dmz-tramaco-comercial-ws/webresources/usuario/autenticar');
define('FW_TRAMACO_GUIA_URL', 'https://wsqa.tramaco.com.ec/dmz-tramaco-comercial-ws/webresources/guiaTk/generarGuia');
define('FW_TRAMACO_PDF_URL', 'https://wsqa.tramaco.com.ec/dmz-tramaco-comercial-ws/webresources/guiaTk/generarPdf');
define('FW_TRAMACO_LOGIN', '1790162524001');
define('FW_TRAMACO_PASSWORD', 'TER.154879.il');

add_action('woocommerce_payment_complete', 'facturacion_woodmart_procesar', 40);
add_action('woocommerce_order_status_processing', 'facturacion_woodmart_procesar', 40);
add_action('woocommerce_order_status_completed', 'facturacion_woodmart_procesar', 40);
add_action('woocommerce_thankyou', 'facturacion_woodmart_thankyou', 5);
add_action('before_woocommerce_pay', 'facturacion_woodmart_pantalla_order_pay');
add_action('woocommerce_receipt_datafast', 'facturacion_woodmart_pantalla_order_pay');
add_action('wp_footer', 'facturacion_woodmart_force_script', 99);
add_action('admin_footer', 'facturacion_woodmart_force_script', 99);
add_action('wp_ajax_fw_tramaco_modal', 'facturacion_woodmart_ajax_modal');
add_action('wp_ajax_nopriv_fw_tramaco_modal', 'facturacion_woodmart_ajax_modal');
add_action('wp_ajax_fw_tramaco_admin_print', 'facturacion_woodmart_ajax_admin_print');
add_action('wp_ajax_fw_sap_reenviar', 'facturacion_woodmart_ajax_sap_reenviar');
add_action('wp_ajax_fw_tramaco_reenviar', 'facturacion_woodmart_ajax_tramaco_reenviar');
add_action('admin_init', 'facturacion_woodmart_admin_imprimir_guia');
add_filter('woocommerce_shop_order_list_table_columns', 'facturacion_woodmart_admin_list_column', 9999);
add_action('woocommerce_shop_order_list_table_custom_column', 'facturacion_woodmart_admin_list_column_content', 10, 2);
add_filter('manage_edit-shop_order_columns', 'facturacion_woodmart_admin_list_column', 9999);
add_filter('manage_woocommerce_page_wc-orders_columns', 'facturacion_woodmart_admin_list_column', 9999);
add_action('manage_shop_order_posts_custom_column', 'facturacion_woodmart_admin_list_column_legacy', 10, 2);
add_action('woocommerce_admin_order_data_after_billing_address', 'facturacion_woodmart_admin_guia_pedido');
add_action('woocommerce_checkout_create_order', 'facturacion_woodmart_guardar_campos_checkout', 20, 2);
add_filter('woocommerce_my_account_my_orders_actions', 'facturacion_woodmart_account_order_actions', 20, 2);
add_filter('woocommerce_account_orders_columns', 'facturacion_woodmart_account_orders_columns', 20);
add_action('woocommerce_my_account_my_orders_column_fw_guia', 'facturacion_woodmart_account_column_guia');
add_action('woocommerce_view_order', 'facturacion_woodmart_account_view_order_guia', 15);

function facturacion_woodmart_procesar($order_id) {
    error_log("INTENTO DE ENVIO ORDEN: $order_id");
    if (!$order_id) {
        return;
    }
    $order = wc_get_order($order_id);
    if (!$order) {
        return;
    }
    if (!$order->is_paid()) {
        error_log("ORDEN $order_id NO PAGADA TODAVIA");
        return;
    }

    facturacion_woodmart_generar_guia_tramaco($order);
    $order = wc_get_order($order_id);

    if (facturacion_woodmart_sap_estado($order) !== 'si') {
        facturacion_woodmart_enviar_sap($order);
    } else {
        error_log("ORDEN $order_id YA FUE ENVIADA A SAP");
    }
}

function facturacion_woodmart_enviar_sap($order) {
    if (!$order) {
        return false;
    }
    $order = facturacion_woodmart_asegurar_series_pedido($order);
    if (!$order) {
        return false;
    }
    $fechaActual = gmdate("Y-m-d\TH:i:s.000\Z");
    $items = array();
    foreach ($order->get_items() as $item) {
        $product = $item->get_product();
        $sku = $product ? ($product->get_sku() ?: "PROD-" . $item->get_product_id()) : "SIN-PROD";
        $linea = array(
            "CodigoArticulo" => $sku,
            "NombreArticulo" => $item->get_name(),
            "Cantidad" => (float) $item->get_quantity(),
            "PrecioUnitario" => round((float) ($product ? $product->get_price() : 0), 2),
            "CodigoAlmacen" => "B01",
            "PorcentajeDescuento" => 0,
            "TotalLinea" => round((float) $item->get_total(), 2)
        );
        $series = facturacion_woodmart_sap_series($order, $item, $product);
        if ($series) {
            $linea['Series'] = $series;
        }
        $items[] = $linea;
    }

    if ((float) $order->get_shipping_total() > 0) {
        $envio_sin_iva = round(((float) $order->get_shipping_total()) / 1.15, 2);
        $items[] = array(
            "CodigoArticulo" => "ENV001",
            "NombreArticulo" => "SERVICIO DE ENVIO",
            "Cantidad" => 1,
            "PrecioUnitario" => $envio_sin_iva,
            "CodigoAlmacen" => "B01",
            "PorcentajeDescuento" => 0,
            "TotalLinea" => $envio_sin_iva
        );
    }

    $tarjeta = array(facturacion_woodmart_sap_pago_datafast($order));

    $payload = array(
        "NroOrden" => $order->get_order_number(),
        "Nroguia" => facturacion_woodmart_sap_nro_guia($order),
        "FechaContable" => $fechaActual,
        "FechaDocumento" => $fechaActual,
        "FechaEntrega" => $fechaActual,
        "Solicitante" => "45",
        "U_EXT_TIPO_PAGO" => "TDC",
        "PagoRecibido" => array("TarjetasCredito" => $tarjeta),
        "Articulos" => $items,
        "Cliente" => array(
            "TipoDocumento" => $order->get_meta('billing_tipodocumento'),
            "IdentidficacionCliente" => $order->get_meta('billing_ruc') ?: "9999999999",
            "NombreCliente" => facturacion_woodmart_sap_nombre_completo_cliente($order),
            "Telefono" => $order->get_billing_phone(),
            "Relacionado" => false,
            "Exterior" => false,
            "Sector" => "-1",
            "Direcciones" => facturacion_woodmart_sap_direcciones($order)
        )
    );

    error_log("JSON SAP PEDIDO " . $order->get_id() . ": " . wp_json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));

    $api_url = "http://186.4.189.142:8080/api/Orden_Venta";
    $token = "eyJhbGciOiJodHRwOi8vd3d3LnczLm9yZy8yMDAxLzA0L3htbGRzaWctbW9yZSNobWFjLXNoYTI1NiIsInR5cCI6IkpXVCJ9.eyJodHRwOi8vc2NoZW1hcy54bWxzb2FwLm9yZy93cy8yMDA1LzA1L2lkZW50aXR5L2NsYWltcy9uYW1lIjoidXN1YXJpbzEiLCJodHRwOi8vc2NoZW1hcy5taWNyb3NvZnQuY29tL3dzLzIwMDgvMDYvaWRlbnRpdHkvY2xhaW1zL3JvbGUiOiJ1c2VyIiwiaHR0cDovL3NjaGVtYXMueG1sc29hcC5vcmcvd3MvMjAwNS8wNS9pZGVudGl0eS9jbGFpbXMvbmFtZWlkZW50aWZpZXIiOiI5NjYxYWUxZC0wZGE2LTQ1NGEtYjQ3NC02N2JmZmIxNzE0MWIiLCJpc3MiOiJleHhpcy5jb20iLCJhdWQiOiJleHhpcy5jb20ifQ.8UYkQH5qKbdyfmv4hEKbRDW7sYjwjHnRBSErcBhG_vw";
    $response = wp_remote_post($api_url, array(
        'method' => 'POST',
        'headers' => array(
            'Authorization' => "Bearer $token",
            'Content-Type' => 'application/json'
        ),
        'body' => wp_json_encode($payload),
        'timeout' => 90
    ));

    if (is_wp_error($response)) {
        error_log("ERROR HTTP SAP: " . $response->get_error_message());
        facturacion_woodmart_sap_marcar($order, false, 0, $response->get_error_message());
        return false;
    }
    $status = (int) wp_remote_retrieve_response_code($response);
    $body = (string) wp_remote_retrieve_body($response);
    error_log("STATUS SAP: $status");
    error_log("RESPUESTA SAP: $body");
    $ok = facturacion_woodmart_sap_es_exito($status, $body);
    facturacion_woodmart_sap_marcar($order, $ok, $status, $body);
    return $ok;
}

function facturacion_woodmart_sap_pago_datafast($order) {
    $pago = array(
        'CodigoTarjetaCredito' => 11,
        'NumeroTarjeta' => '',
        'TarjetaValidaHasta' => '2030-12-31T00:00:00Z',
        'Comprobante' => '',
        'Voucher' => '',
        'Lote' => '',
        'MontoTarjeta' => round((float) $order->get_total(), 2)
    );
    $row = facturacion_woodmart_datafast_transaccion($order);
    $json = array();
    if ($row && !empty($row['response_json'])) {
        $decoded = json_decode($row['response_json'], true);
        if (is_array($decoded)) {
            $json = $decoded;
        }
    }

    $last4 = '';
    if ($row) {
        foreach (array('last_4_digits', 'last_4_Digits', 'last4Digits') as $key) {
            if (!empty($row[$key])) {
                $last4 = preg_replace('/\D+/', '', (string) $row[$key]);
                break;
            }
        }
    }
    if ($last4 === '' && isset($json['card']['last4Digits'])) {
        $last4 = preg_replace('/\D+/', '', (string) $json['card']['last4Digits']);
    }
    $bin = '';
    if ($row && !empty($row['bin'])) {
        $bin = preg_replace('/\D+/', '', (string) $row['bin']);
    }
    if ($bin === '' && isset($json['card']['bin'])) {
        $bin = preg_replace('/\D+/', '', (string) $json['card']['bin']);
    }
    $enmascarada = '';
    foreach (array('number', 'maskedPan', 'maskedNumber', 'pan') as $card_key) {
        if (empty($json['card'][$card_key])) {
            continue;
        }
        $candidato = preg_replace('/\s+/', '', (string) $json['card'][$card_key]);
        if ($candidato !== '' && stripos($candidato, 'x') !== false) {
            $enmascarada = $candidato;
            break;
        }
    }
    if ($enmascarada === '' && $last4 !== '') {
        $longitud = 16;
        $visibles = strlen($bin) + strlen($last4);
        $ocultos = max(4, $longitud - $visibles);
        $enmascarada = $bin . str_repeat('x', $ocultos) . $last4;
    }
    $pago['NumeroTarjeta'] = $enmascarada;

    $auth = ($row && !empty($row['auth_code'])) ? trim((string) $row['auth_code']) : '';
    if ($auth === '') {
        $auth = facturacion_woodmart_datafast_detalle($json, array('AuthCode', 'AuthorizationCode'));
    }
    if ($auth === '') {
        $auth = facturacion_woodmart_datafast_auth_desde_notas($order);
    }

    $voucher = ($row && !empty($row['reference_no'])) ? trim((string) $row['reference_no']) : '';
    if ($voucher === '') {
        $voucher = facturacion_woodmart_datafast_detalle($json, array('ReferenceNo', 'Voucher', 'Receipt', 'Recibo', 'ReceiptNo'));
    }

    $lote = ($row && !empty($row['batch_no'])) ? trim((string) $row['batch_no']) : '';
    if ($lote === '') {
        $lote = facturacion_woodmart_datafast_detalle($json, array('BatchNo', 'Lote', 'Batch'));
    }

    $pago['Voucher'] = $voucher !== '' ? $voucher : $auth;
    $pago['Lote'] = $lote;
    $pago['Comprobante'] = $auth !== '' ? $auth : $pago['Voucher'];

    $month = isset($json['card']['expiryMonth']) ? (string) $json['card']['expiryMonth'] : '';
    $year = isset($json['card']['expiryYear']) ? (string) $json['card']['expiryYear'] : '';
    if ($month !== '' && $year !== '') {
        if (strlen($year) === 2) {
            $year = '20' . $year;
        }
        $pago['TarjetaValidaHasta'] = $year . '-' . str_pad($month, 2, '0', STR_PAD_LEFT) . '-01T00:00:00Z';
    }

    if ($row) {
        if (!empty($row['total_amount'])) {
            $pago['MontoTarjeta'] = round((float) $row['total_amount'], 2);
        } elseif (!empty($row['amount'])) {
            $pago['MontoTarjeta'] = round((float) $row['amount'], 2);
        }
    }

    if ($pago['NumeroTarjeta'] === '' || $pago['Voucher'] === '' || $pago['Lote'] === '') {
        error_log('SAP DATAFAST INCOMPLETO pedido ' . $order->get_id() . ' tarjeta=' . $pago['NumeroTarjeta'] . ' voucher=' . $pago['Voucher'] . ' lote=' . $pago['Lote'] . ' auth=' . $pago['Comprobante']);
    }

    return $pago;
}

function facturacion_woodmart_datafast_transaccion($order) {
    global $wpdb;
    if (!$order || !isset($wpdb)) {
        return null;
    }
    $table = $wpdb->prefix . 'datafast_transactions';
    $existe = $wpdb->get_var($wpdb->prepare('SHOW TABLES LIKE %s', $table));
    if (!$existe) {
        return null;
    }
    $row = $wpdb->get_row($wpdb->prepare(
        "SELECT * FROM {$table} WHERE cart_id = %d ORDER BY id DESC LIMIT 1",
        (int) $order->get_id()
    ), ARRAY_A);
    return is_array($row) ? $row : null;
}

function facturacion_woodmart_datafast_detalle($json, $keys) {
    $detalles = array();
    if (isset($json['resultDetails']) && is_array($json['resultDetails'])) {
        $detalles = $json['resultDetails'];
    }
    foreach ((array) $keys as $key) {
        if (!empty($detalles[$key])) {
            return trim((string) $detalles[$key]);
        }
        if (!empty($json[$key])) {
            return trim((string) $json[$key]);
        }
    }
    return '';
}

function facturacion_woodmart_datafast_auth_desde_notas($order) {
    if (!function_exists('wc_get_order_notes')) {
        return '';
    }
    $notes = wc_get_order_notes(array('order_id' => $order->get_id(), 'limit' => 20));
    foreach ((array) $notes as $note) {
        $texto = isset($note->content) ? (string) $note->content : '';
        if (preg_match('/Authorization Code is:\s*(\S+)/i', $texto, $m)) {
            return trim($m[1]);
        }
    }
    return '';
}

function facturacion_woodmart_checkout_valor($order, $key) {
    $key = (string) $key;
    if ($key === 'billing_first_name') {
        $val = trim((string) $order->get_billing_first_name());
        if ($val !== '') {
            return $val;
        }
    }
    if ($key === 'billing_last_name') {
        $val = trim((string) $order->get_billing_last_name());
        if ($val !== '') {
            return $val;
        }
    }
    $val = facturacion_woodmart_meta($order, array($key), '');
    return is_scalar($val) ? trim((string) $val) : '';
}

function facturacion_woodmart_sap_nombre_apellido_checkout($order) {
    $nombres = '';
    $apellidos = '';
    $fields = get_option('wc_fields_billing', array());
    if (is_array($fields)) {
        foreach ($fields as $key => $field) {
            if (!is_array($field)) {
                continue;
            }
            $label = strtolower(trim(wp_strip_all_tags(isset($field['label']) ? (string) $field['label'] : '')));
            if ($label === '') {
                continue;
            }
            $val = facturacion_woodmart_checkout_valor($order, $key);
            if ($val === '') {
                continue;
            }
            if ($apellidos === '' && strpos($label, 'apellido') !== false) {
                $apellidos = $val;
                continue;
            }
            if ($nombres === '' && strpos($label, 'nombre') !== false && strpos($label, 'empresa') === false) {
                $nombres = $val;
            }
        }
    }
    if ($nombres === '') {
        $nombres = trim((string) facturacion_woodmart_meta($order, array(
            'billing_nombres_completos',
            'billing_nombres',
            'nombres_completos'
        ), ''));
    }
    if ($apellidos === '') {
        $apellidos = trim((string) facturacion_woodmart_meta($order, array(
            'billing_apellidos_completos',
            'billing_apellidos',
            'apellidos_completos'
        ), ''));
    }
    if ($nombres === '') {
        $nombres = trim((string) $order->get_billing_last_name());
    }
    if ($apellidos === '') {
        $apellidos = trim((string) $order->get_billing_first_name());
    }
    return array($nombres, $apellidos);
}

function facturacion_woodmart_sap_nombres_completos($order) {
    $par = facturacion_woodmart_sap_nombre_apellido_checkout($order);
    return $par[0];
}

function facturacion_woodmart_sap_apellidos_completos($order) {
    $par = facturacion_woodmart_sap_nombre_apellido_checkout($order);
    return $par[1];
}

function facturacion_woodmart_sap_nombre_completo_cliente($order) {
    return trim(facturacion_woodmart_sap_apellidos_completos($order) . ' ' . facturacion_woodmart_sap_nombres_completos($order));
}

function facturacion_woodmart_asegurar_series_pedido($order) {
    if (!$order) {
        return $order;
    }
    if (class_exists('Termalimex_Series_Stock') && is_callable(array('Termalimex_Series_Stock', 'assign_serials_to_order'))) {
        Termalimex_Series_Stock::assign_serials_to_order($order);
    }
    $fresh = wc_get_order($order->get_id());
    if ($fresh) {
        foreach ($fresh->get_items() as $item) {
            if (method_exists($item, 'read_meta_data')) {
                $item->read_meta_data(true);
            }
        }
        return $fresh;
    }
    return $order;
}

function facturacion_woodmart_sap_nro_guia($order) {
    $guia = (string) $order->get_meta('_tramaco_guia');
    if ($guia === '') {
        $guia = (string) $order->get_meta('_termalimex_nro_guia');
    }
    return $guia;
}

function facturacion_woodmart_sap_fecha($valor) {
    $valor = trim((string) $valor);
    if ($valor === '' || $valor === '0000-00-00' || $valor === '0000-00-00 00:00:00') {
        return '';
    }
    $ts = strtotime($valor);
    if (!$ts) {
        return '';
    }
    return gmdate('Y-m-d', $ts);
}

function facturacion_woodmart_sap_meta_valor($item, $product, $keys) {
    foreach ((array) $keys as $key) {
        $val = $item ? $item->get_meta($key) : '';
        if ($val === '' || $val === null) {
            $val = $item ? $item->get_meta('_' . ltrim($key, '_')) : '';
        }
        if (($val === '' || $val === null) && $product) {
            $val = $product->get_meta($key);
            if ($val === '' || $val === null) {
                $val = $product->get_meta('_' . ltrim($key, '_'));
            }
        }
        if ($val !== '' && $val !== null) {
            return $val;
        }
    }
    return '';
}

function facturacion_woodmart_sap_normalizar_assigned($assigned) {
    if (is_string($assigned) && $assigned !== '') {
        $un = maybe_unserialize($assigned);
        if (is_array($un)) {
            $assigned = $un;
        } else {
            $decoded = json_decode($assigned, true);
            if (is_array($decoded)) {
                $assigned = $decoded;
            }
        }
    }
    return is_array($assigned) ? $assigned : array();
}

function facturacion_woodmart_sap_series($order, $item, $product) {
    $series = array();
    $item_id = $item ? (int) $item->get_id() : 0;

    $assigned = array();
    if ($item_id) {
        $assigned = wc_get_order_item_meta($item_id, '_termalimex_serials_assigned', true);
    }
    if ((!is_array($assigned) || empty($assigned)) && $item) {
        if (method_exists($item, 'read_meta_data')) {
            $item->read_meta_data(true);
        }
        $assigned = $item->get_meta('_termalimex_serials_assigned', true);
    }
    $assigned = facturacion_woodmart_sap_normalizar_assigned($assigned);
    if (!empty($assigned)) {
        foreach ($assigned as $row) {
            if (!is_array($row)) {
                continue;
            }
            $numero = trim((string) ($row['serial'] ?? $row['NumeroSerie'] ?? $row['numero_serie'] ?? ''));
            if ($numero === '') {
                continue;
            }
            $series[] = array(
                'IdSerie' => (int) ($row['id_serie'] ?? $row['IdSerie'] ?? 0),
                'NumeroSerie' => $numero,
                'FechaVencimiento' => facturacion_woodmart_sap_fecha($row['expiry'] ?? $row['FechaVencimiento'] ?? $row['fecha_vencimiento'] ?? '')
            );
        }
        if ($series) {
            error_log('SAP SERIES ITEM ' . ($item ? $item->get_id() : 0) . ': ' . wp_json_encode($series, JSON_UNESCAPED_UNICODE));
            return $series;
        }
    }

    if ($product && $order) {
        $product_serials = $product->get_meta('_termalimex_serials');
        if (!is_array($product_serials)) {
            $product_serials = get_post_meta($product->get_id(), '_termalimex_serials', true);
        }
        if (is_array($product_serials)) {
            foreach ($product_serials as $row) {
                if (!is_array($row)) {
                    continue;
                }
                $order_ref = (int) ($row['order_id'] ?? 0);
                $item_ref = (int) ($row['order_item_id'] ?? 0);
                if ($order_ref !== (int) $order->get_id()) {
                    continue;
                }
                if ($item_ref && $item && $item_ref !== (int) $item->get_id()) {
                    continue;
                }
                $numero = trim((string) ($row['serial'] ?? ''));
                if ($numero === '') {
                    continue;
                }
                $series[] = array(
                    'IdSerie' => (int) ($row['id_serie'] ?? 0),
                    'NumeroSerie' => $numero,
                    'FechaVencimiento' => facturacion_woodmart_sap_fecha($row['expiry'] ?? '')
                );
            }
            if ($series) {
                return $series;
            }
        }
    }

    $id_base = (int) facturacion_woodmart_sap_meta_valor($item, $product, array('IdSerie', 'id_serie', 'sap_id_serie'));

    $raw = facturacion_woodmart_sap_meta_valor($item, $product, array('Series', 'series', 'sap_series'));
    if (is_string($raw) && $raw !== '') {
        $decoded = json_decode($raw, true);
        if (is_array($decoded)) {
            $raw = $decoded;
        }
    }
    if (is_array($raw)) {
        foreach ($raw as $row) {
            if (!is_array($row)) {
                continue;
            }
            $numero = (string) ($row['NumeroSerie'] ?? $row['numero'] ?? $row['serial'] ?? $row['serial_key'] ?? '');
            if ($numero === '') {
                continue;
            }
            $id = (int) ($row['IdSerie'] ?? $row['id'] ?? 0);
            $fecha = facturacion_woodmart_sap_fecha($row['FechaVencimiento'] ?? $row['fecha'] ?? $row['expire_date'] ?? '');
            $series[] = array(
                'IdSerie' => $id ?: ($id_base ?: count($series) + 1),
                'NumeroSerie' => $numero,
                'FechaVencimiento' => $fecha
            );
        }
    }

    if (!$series && function_exists('wcsn_get_serial_numbers') && $order) {
        $args = array(
            'order_id' => $order->get_id(),
            'product_id' => $item->get_product_id(),
            'limit' => -1
        );
        $rows = wcsn_get_serial_numbers($args);
        if (is_array($rows)) {
            foreach ($rows as $row) {
                $numero = is_object($row) ? (string) ($row->serial_key ?? $row->serial_number ?? '') : (string) ($row['serial_key'] ?? $row['serial_number'] ?? '');
                if ($numero === '') {
                    continue;
                }
                $exp = is_object($row) ? ($row->expire_date ?? $row->expire_at ?? '') : ($row['expire_date'] ?? '');
                $id = is_object($row) ? (int) ($row->id ?? 0) : (int) ($row['id'] ?? 0);
                $series[] = array(
                    'IdSerie' => $id ?: ($id_base ?: count($series) + 1),
                    'NumeroSerie' => $numero,
                    'FechaVencimiento' => facturacion_woodmart_sap_fecha($exp)
                );
            }
        }
    }

    if (!$series) {
        $numeros = facturacion_woodmart_sap_meta_valor($item, $product, array(
            'NumeroSerie', 'numero_serie', 'serial', 'serial_number', 'numero_de_serie'
        ));
        $fecha = facturacion_woodmart_sap_fecha(facturacion_woodmart_sap_meta_valor($item, $product, array(
            'FechaVencimiento', 'fecha_vencimiento', 'fecha_expiracion', 'expire_date', 'expiration'
        )));
        if ($numeros !== '') {
            if (is_array($numeros)) {
                $lista = $numeros;
            } else {
                $lista = preg_split('/[\r\n,;]+/', (string) $numeros, -1, PREG_SPLIT_NO_EMPTY);
            }
            foreach ($lista as $numero) {
                $numero = trim((string) $numero);
                if ($numero === '') {
                    continue;
                }
                $series[] = array(
                    'IdSerie' => $id_base ?: count($series) + 1,
                    'NumeroSerie' => $numero,
                    'FechaVencimiento' => $fecha
                );
            }
        }
    }

    if (!$series && $product && $product->get_meta('_termalimex_serial_control') === 'yes') {
        error_log('SAP SERIES VACIAS pedido ' . ($order ? $order->get_id() : 0) . ' item ' . $item_id . ' sku ' . $product->get_sku());
    }

    return $series;
}

function facturacion_woodmart_sap_linea_direccion($address_1, $address_2) {
    $linea = trim(implode(' ', array_filter(array(
        trim((string) $address_1),
        trim((string) $address_2)
    ))));
    return $linea !== '' ? $linea : 'SIN DIRECCION';
}

function facturacion_woodmart_sap_direcciones($order) {
    $correo = $order->get_billing_email();
    $envio = facturacion_woodmart_sap_linea_direccion(
        $order->get_shipping_address_1() ?: $order->get_billing_address_1(),
        $order->get_shipping_address_2() ?: $order->get_billing_address_2()
    );
    $factura = facturacion_woodmart_sap_linea_direccion(
        $order->get_billing_address_1(),
        $order->get_billing_address_2()
    );
    $prov_envio = (string) (facturacion_woodmart_meta($order, array('shipping_provincia', 'billing_provincia')) ?: ($order->get_shipping_state() ?: $order->get_billing_state()));
    $prov_factura = (string) (facturacion_woodmart_meta($order, array('billing_provincia')) ?: $order->get_billing_state());
    return array(
        array(
            'Local' => 'ENVIO',
            'CiudadLocal' => $order->get_shipping_city() ?: $order->get_billing_city(),
            'ProvinciaLocal' => $prov_envio,
            'Pais' => 'EC',
            'DireccionLocal' => $envio,
            'Correo' => $correo,
            'addressType' => 'S'
        ),
        array(
            'Local' => 'FACTURA',
            'CiudadLocal' => $order->get_billing_city(),
            'ProvinciaLocal' => $prov_factura,
            'Pais' => 'EC',
            'DireccionLocal' => 'DIRECCION FACTURA ' . $factura,
            'Correo' => $correo,
            'addressType' => 'B'
        )
    );
}

function facturacion_woodmart_sap_es_exito($status, $body) {
    if ($status >= 200 && $status < 300) {
        return true;
    }
    $data = json_decode((string) $body, true);
    if (!is_array($data)) {
        return false;
    }
    if (!empty($data['DocEntry']) || !empty($data['docEntry']) || !empty($data['NroOrden'])) {
        return true;
    }
    $msg = strtolower((string) ($data['mensaje'] ?? $data['message'] ?? $data['Message'] ?? ''));
    if ($msg !== '' && (strpos($msg, 'exito') !== false || strpos($msg, 'success') !== false || strpos($msg, 'ok') !== false)) {
        return true;
    }
    return false;
}

function facturacion_woodmart_sap_marcar($order, $ok, $status, $body) {
    $order = wc_get_order($order->get_id());
    if (!$order) {
        return;
    }
    $texto = trim('HTTP ' . (int) $status . "\n" . substr((string) $body, 0, 4000));
    $order->update_meta_data('_sap_enviado', $ok ? 'si' : 'no');
    $order->update_meta_data('_sap_respuesta', $texto);
    $order->update_meta_data('_sap_error', $ok ? '' : $texto);
    $order->update_meta_data('_sap_http_status', (string) $status);
    if ($ok) {
        $order->add_order_note('Pedido enviado a SAP correctamente. ' . $texto);
    } else {
        $order->add_order_note('Error al enviar pedido a SAP. ' . $texto);
    }
    $order->save();
}

function facturacion_woodmart_sap_estado($order) {
    $v = strtolower(trim((string) $order->get_meta('_sap_enviado')));
    if (in_array($v, array('si', '1', 'true', 'yes'), true)) {
        return 'si';
    }
    if (in_array($v, array('no', '0', 'false'), true)) {
        return 'no';
    }
    return '';
}

function facturacion_woodmart_sap_respuesta($order) {
    $r = trim((string) $order->get_meta('_sap_respuesta'));
    if ($r !== '') {
        return $r;
    }
    return trim((string) $order->get_meta('_sap_error'));
}

function facturacion_woodmart_ajax_sap_reenviar() {
    if (!current_user_can('manage_woocommerce')) {
        wp_send_json_error(array('message' => 'No autorizado'));
    }
    $order_id = absint($_POST['order_id'] ?? 0);
    check_ajax_referer('fw_sap_reenviar_' . $order_id, 'nonce');
    $order = wc_get_order($order_id);
    if (!$order) {
        wp_send_json_error(array('message' => 'Pedido no encontrado'));
    }
    error_log("REENVIO SAP PEDIDO " . $order_id);
    $ok = facturacion_woodmart_enviar_sap($order);
    $order = wc_get_order($order_id);
    if ($ok || facturacion_woodmart_sap_estado($order) === 'si') {
        wp_send_json_success(array(
            'estado' => 'si',
            'message' => 'Pedido reenviado a SAP',
            'respuesta' => facturacion_woodmart_sap_respuesta($order)
        ));
    }
    wp_send_json_error(array(
        'message' => facturacion_woodmart_sap_respuesta($order) ?: 'No se pudo enviar a SAP'
    ));
}

function facturacion_woodmart_thankyou($order_id) {
    $order = wc_get_order($order_id);
    if ($order && $order->is_paid()) {
        facturacion_woodmart_generar_guia_tramaco($order);
    }
}

function facturacion_woodmart_pantalla_order_pay($order_id = 0) {
    if (!$order_id) {
        $order_id = absint(get_query_var('order-pay'));
    }
    $order_id = absint($order_id);
    if (!$order_id) {
        return;
    }
    $order = wc_get_order($order_id);
    if (!$order) {
        return;
    }
    if ($order->is_paid()) {
        facturacion_woodmart_generar_guia_tramaco($order);
        $order = wc_get_order($order_id);
    }
    $guia = $order->get_meta('_tramaco_guia');
    if (!$guia) {
        return;
    }
    echo '<p id="fw-tramaco-guia-num" style="margin:16px 0;font-size:16px;">';
    echo '<strong>Numero de guia:</strong> ';
    echo facturacion_woodmart_guia_rastreo_html($guia);
    echo '</p>';
}

function facturacion_woodmart_generar_guia_tramaco($order) {
    if (!$order) {
        return false;
    }
    if ($order->get_meta('_tramaco_guia')) {
        if (!$order->get_meta('_tramaco_pdf_url')) {
            facturacion_woodmart_generar_pdf_tramaco($order, $order->get_meta('_tramaco_guia'));
        }
        if (facturacion_woodmart_tramaco_estado($order) !== 'si') {
            facturacion_woodmart_tramaco_marcar($order, true, 200, 'Guia existente: ' . $order->get_meta('_tramaco_guia'));
        }
        return true;
    }
    $token = facturacion_woodmart_tramaco_token();
    if (!$token) {
        facturacion_woodmart_tramaco_marcar($order, false, 0, 'No se pudo autenticar en Tramaco');
        return false;
    }
    $payload = facturacion_woodmart_payload_guia($order);
    error_log("JSON TRAMACO GUIA PEDIDO " . $order->get_id() . ": " . wp_json_encode($payload));
    $response = wp_remote_post(FW_TRAMACO_GUIA_URL, array(
        'method' => 'POST',
        'headers' => array(
            'Content-Type' => 'application/json',
            'Authorization' => $token
        ),
        'body' => wp_json_encode($payload),
        'timeout' => 60,
        'sslverify' => false
    ));
    if (is_wp_error($response)) {
        facturacion_woodmart_tramaco_marcar($order, false, 0, $response->get_error_message());
        return false;
    }
    $status = (int) wp_remote_retrieve_response_code($response);
    $body = (string) wp_remote_retrieve_body($response);
    error_log("RESPUESTA TRAMACO GUIA: " . substr($body, 0, 2000));
    $data = json_decode($body, true);
    $guia = facturacion_woodmart_extraer_guia($data, $body);
    if (!$guia) {
        facturacion_woodmart_tramaco_marcar($order, false, $status, $body !== '' ? $body : 'No se obtuvo numero de guia');
        return false;
    }
    $order = wc_get_order($order->get_id());
    $order->update_meta_data('_tramaco_guia', $guia);
    $order->update_meta_data('_termalimex_nro_guia', $guia);
    $order->add_order_note('Guia Tramaco generada: ' . $guia);
    $order->save();
    facturacion_woodmart_tramaco_marcar($order, true, $status, $body !== '' ? $body : ('Guia: ' . $guia));
    facturacion_woodmart_generar_pdf_tramaco($order, $guia, $token);
    return true;
}

function facturacion_woodmart_tramaco_marcar($order, $ok, $status, $body) {
    $order = wc_get_order($order->get_id());
    if (!$order) {
        return;
    }
    $texto = trim('HTTP ' . (int) $status . "\n" . substr((string) $body, 0, 4000));
    $order->update_meta_data('_tramaco_enviado', $ok ? 'si' : 'no');
    $order->update_meta_data('_tramaco_respuesta', $texto);
    $order->update_meta_data('_tramaco_error', $ok ? '' : $texto);
    $order->update_meta_data('_tramaco_http_status', (string) $status);
    $order->save();
}

function facturacion_woodmart_tramaco_estado($order) {
    $v = strtolower(trim((string) $order->get_meta('_tramaco_enviado')));
    if (in_array($v, array('si', '1', 'true', 'yes'), true)) {
        return 'si';
    }
    if (in_array($v, array('no', '0', 'false'), true)) {
        return 'no';
    }
    if ($order->get_meta('_tramaco_guia')) {
        return 'si';
    }
    $err = trim((string) $order->get_meta('_tramaco_error'));
    if ($err !== '') {
        return 'no';
    }
    return '';
}

function facturacion_woodmart_tramaco_respuesta($order) {
    $r = trim((string) $order->get_meta('_tramaco_respuesta'));
    if ($r !== '') {
        return $r;
    }
    $err = trim((string) $order->get_meta('_tramaco_error'));
    if ($err !== '') {
        return $err;
    }
    $guia = $order->get_meta('_tramaco_guia');
    return $guia ? ('Guia: ' . $guia) : '';
}

function facturacion_woodmart_ajax_tramaco_reenviar() {
    if (!current_user_can('manage_woocommerce')) {
        wp_send_json_error(array('message' => 'No autorizado'));
    }
    $order_id = absint($_POST['order_id'] ?? 0);
    check_ajax_referer('fw_tramaco_reenviar_' . $order_id, 'nonce');
    $order = wc_get_order($order_id);
    if (!$order) {
        wp_send_json_error(array('message' => 'Pedido no encontrado'));
    }
    $ok = facturacion_woodmart_generar_guia_tramaco($order);
    $order = wc_get_order($order_id);
    if ($ok || facturacion_woodmart_tramaco_estado($order) === 'si') {
        wp_send_json_success(array(
            'estado' => 'si',
            'message' => 'Guia generada',
            'respuesta' => facturacion_woodmart_tramaco_respuesta($order)
        ));
    }
    wp_send_json_error(array(
        'message' => facturacion_woodmart_tramaco_respuesta($order) ?: 'No se pudo generar la guia'
    ));
}

function facturacion_woodmart_generar_pdf_tramaco($order, $guia, $token = '') {
    if (!$token) {
        $token = facturacion_woodmart_tramaco_token();
    }
    if (!$token || !$guia) {
        return;
    }
    $response = wp_remote_post(FW_TRAMACO_PDF_URL, array(
        'method' => 'POST',
        'headers' => array(
            'Content-Type' => 'application/json',
            'Authorization' => $token
        ),
        'body' => wp_json_encode(array('guias' => array((string) $guia))),
        'timeout' => 60,
        'sslverify' => false
    ));
    if (is_wp_error($response)) {
        return;
    }
    $body = wp_remote_retrieve_body($response);
    $pdf_bin = facturacion_woodmart_extraer_pdf($body);
    if (!$pdf_bin) {
        error_log("TRAMACO PDF NO DECODIFICADO");
        return;
    }
    $uploads = wp_upload_dir();
    $dir = trailingslashit($uploads['basedir']) . 'tramaco-guias';
    wp_mkdir_p($dir);
    $filename = 'guia-' . $order->get_id() . '-' . preg_replace('/[^A-Za-z0-9\-]/', '', $guia) . '.pdf';
    $path = trailingslashit($dir) . $filename;
    file_put_contents($path, $pdf_bin);
    $url = trailingslashit($uploads['baseurl']) . 'tramaco-guias/' . $filename;
    $order->update_meta_data('_tramaco_pdf_url', $url);
    $order->update_meta_data('_tramaco_pdf_path', $path);
    $order->save();
    error_log("TRAMACO PDF GUARDADO " . $url);
}

function facturacion_woodmart_tramaco_token() {
    $response = wp_remote_post(FW_TRAMACO_AUTH_URL, array(
        'method' => 'POST',
        'headers' => array('Content-Type' => 'application/json'),
        'body' => wp_json_encode(array(
            'login' => FW_TRAMACO_LOGIN,
            'password' => FW_TRAMACO_PASSWORD
        )),
        'timeout' => 30,
        'sslverify' => false
    ));
    if (is_wp_error($response)) {
        return false;
    }
    $data = json_decode(wp_remote_retrieve_body($response), true);
    return $data['salidaAutenticarUsuarioJWTWs']['token'] ?? false;
}

function facturacion_woodmart_guardar_campos_checkout($order, $data) {
    $keys = array(
        'billing_parroquia',
        'billing_provincia',
        'billing_canton',
        'billing_ruc',
        'billing_tipodocumento',
        'billing_numero'
    );
    foreach ($keys as $key) {
        $val = '';
        if (isset($_POST[$key])) {
            $val = sanitize_text_field(wp_unslash($_POST[$key]));
        } elseif (is_array($data) && isset($data[$key])) {
            $val = sanitize_text_field($data[$key]);
        }
        if ($val !== '') {
            $order->update_meta_data($key, $val);
        }
    }
}

function facturacion_woodmart_meta($order, $keys, $default = '') {
    foreach ((array) $keys as $key) {
        $val = $order->get_meta($key);
        if ($val === '' || $val === null) {
            $val = $order->get_meta('_' . ltrim($key, '_'));
        }
        if ($val !== '' && $val !== null) {
            return $val;
        }
    }
    return $default;
}

function facturacion_woodmart_tipo_iden($order, $ci) {
    $tipo = strtolower((string) facturacion_woodmart_meta($order, array('billing_tipodocumento')));
    $digits = preg_replace('/\D+/', '', (string) $ci);
    if (preg_match('/04|ruc/', $tipo) || strlen($digits) === 13) {
        if ($digits === '9999999999999') {
            return '07';
        }
        return '04';
    }
    if (preg_match('/06|pasap/', $tipo)) {
        return '06';
    }
    if (preg_match('/07|final|consumidor/', $tipo)) {
        return '07';
    }
    if (preg_match('/09|placa/', $tipo)) {
        return '09';
    }
    if (preg_match('/08|exter/', $tipo)) {
        return '08';
    }
    if (preg_match('/05|cedul|c[eé]dul/', $tipo) || strlen($digits) === 10) {
        return '05';
    }
    return '05';
}

function facturacion_woodmart_numero_casa($order, $calle) {
    $numero = facturacion_woodmart_meta($order, array('billing_numero', 'shipping_numero'));
    if ($numero !== '') {
        return $numero;
    }
    if (preg_match('/(?:n[°ºo.\s]*)?(\d+[A-Za-z\-]*)\s*$/i', (string) $calle, $m)) {
        return $m[1];
    }
    return 'SN';
}

function facturacion_woodmart_payload_guia($order) {
    $first = $order->get_shipping_first_name() ?: $order->get_billing_first_name();
    $last = $order->get_shipping_last_name() ?: $order->get_billing_last_name();
    if ($last === '') {
        $last = 'N/A';
    }
    $phone = preg_replace('/\D+/', '', (string) ($order->get_shipping_phone() ?: $order->get_billing_phone()));
    if ($phone === '') {
        $phone = '0999999999';
    }
    $ci = facturacion_woodmart_meta($order, array('billing_ruc', 'billing_cedula'), '');
    if ($ci === '') {
        $ci = '9999999999';
    }
    $parroquia = facturacion_woodmart_meta($order, array('billing_parroquia', 'shipping_parroquia'), 0);
    $calle = $order->get_shipping_address_1() ?: $order->get_billing_address_1();
    $calle2 = $order->get_shipping_address_2() ?: $order->get_billing_address_2();
    $ciudad = $order->get_shipping_city() ?: $order->get_billing_city();
    $estado = $order->get_shipping_state() ?: $order->get_billing_state();
    if ($calle2 === '') {
        $calle2 = $ciudad ?: 'S/N';
    }
    $nota = trim((string) $order->get_customer_note());
    $referencia = $nota !== '' ? $nota : trim($ciudad . ' ' . $estado . ' Pedido ' . $order->get_order_number());
    $postal = $order->get_shipping_postcode() ?: $order->get_billing_postcode();
    $peso = 0;
    $alto = 0;
    $ancho = 0;
    $largo = 0;
    $obs = array();
    $bultos = 1;
    foreach ($order->get_items() as $item) {
        $qty = (float) $item->get_quantity();
        $product = $item->get_product();
        $sku = $product ? ($product->get_sku() ?: '') : '';
        if ($product) {
            $peso += ((float) $product->get_weight()) * $qty;
            $alto = max($alto, (float) $product->get_height());
            $ancho = max($ancho, (float) $product->get_width());
            $largo = max($largo, (float) $product->get_length());
        }
        $obs[] = trim(($sku ? $sku . ' - ' : '') . $item->get_name() . ' x ' . $item->get_quantity());
    }
    if ($peso <= 0) {
        $peso = 0.15;
    }
    if ($bultos < 1) {
        $bultos = 1;
    }
    $descripcion = implode(' / ', $obs);
    if (strlen($descripcion) > 220) {
        $descripcion = substr($descripcion, 0, 217) . '...';
    }
    $tipo = facturacion_woodmart_tipo_iden($order, $ci);
    return array(
        'lstCargaDestino' => array(array(
            'id' => (int) $order->get_id(),
            'datoAdicional' => array(
                'motivo' => '',
                'citacion' => '',
                'boleta' => ''
            ),
            'destinatario' => array(
                'codigoPostal' => $postal ?: '',
                'nombres' => $first ?: 'CLIENTE',
                'codigoParroquia' => (int) $parroquia,
                'email' => $order->get_billing_email() ?: '',
                'apellidos' => $last,
                'callePrimaria' => $calle ?: 'SIN DIRECCION',
                'telefono' => $phone,
                'calleSecundaria' => $calle2,
                'tipoIden' => $tipo,
                'referencia' => $referencia,
                'ciRuc' => $ci,
                'numero' => facturacion_woodmart_numero_casa($order, $calle)
            ),
            'carga' => array(
                'localidad' => 23210,
                'adjuntos' => false,
                'referenciaTercero' => 'Pedido WC ' . $order->get_order_number(),
                'largo' => $largo ?: 0,
                'descripcion' => $descripcion ?: ('Pedido ' . $order->get_order_number()),
                'valorCobro' => 0,
                'valorAsegurado' => 0,
                'contrato' => 7514,
                'peso' => (string) round($peso, 2),
                'observacion' => implode('; ', $obs),
                'producto' => ($peso <= 50) ? '36' : '1',
                'ancho' => $ancho ?: '',
                'bultos' => (string) $bultos,
                'cajas' => '1',
                'cantidadDoc' => '0',
                'alto' => $alto ?: '',
                'guia' => ''
            )
        )),
        'remitente' => array(
            'codigoPostal' => '171004',
            'nombres' => 'TERMALIMEX',
            'codigoParroquia' => 317,
            'email' => get_option('woocommerce_email_from_address') ?: get_option('admin_email'),
            'apellidos' => 'CIA LTDA',
            'callePrimaria' => 'AV. AMAZONAS',
            'telefono' => '0984697817',
            'calleSecundaria' => 'N/A',
            'tipoIden' => '04',
            'referencia' => 'Bodega Termalimex',
            'ciRuc' => '1790162524001',
            'numero' => 'SN'
        )
    );
}

function facturacion_woodmart_extraer_guia($data, $raw = '') {
    if (is_array($data)) {
        $g = $data['salidaGenerarGuiaWs']['lstGuias'][0]['guia'] ?? '';
        if ($g) {
            return (string) $g;
        }
    }
    if (preg_match('/\b\d{12,20}\b/', $raw, $m)) {
        return $m[0];
    }
    return '';
}

function facturacion_woodmart_extraer_pdf($body) {
    if (!$body) {
        return '';
    }
    $pos = strpos($body, '%PDF');
    if ($pos !== false) {
        return substr($body, $pos);
    }
    $bin = base64_decode($body, true);
    if ($bin && strpos($bin, '%PDF') === 0) {
        return $bin;
    }
    return '';
}

function facturacion_woodmart_pdf_view_url($order) {
    $path = $order->get_meta('_tramaco_pdf_path');
    if ($path && file_exists($path)) {
        return trailingslashit(wp_upload_dir()['baseurl']) . 'tramaco-guias/' . basename($path);
    }
    return $order->get_meta('_tramaco_pdf_url');
}

function facturacion_woodmart_ajax_modal() {
    $order_id = absint($_REQUEST['order_id'] ?? 0);
    $key = isset($_REQUEST['key']) ? sanitize_text_field(wp_unslash($_REQUEST['key'])) : '';
    $order = wc_get_order($order_id);
    if (!$order) {
        wp_send_json_error();
    }
    $uid = get_current_user_id();
    $ok = current_user_can('manage_woocommerce');
    if (!$ok && $key !== '' && $order->get_order_key() === $key) {
        $ok = true;
    }
    if (!$ok && $uid && (int) $order->get_customer_id() === (int) $uid) {
        $ok = true;
    }
    if (!$ok) {
        wp_send_json_error();
    }
    if ($order->is_paid()) {
        facturacion_woodmart_generar_guia_tramaco($order);
        $order = wc_get_order($order_id);
    }
    wp_send_json_success(array(
        'guia' => $order->get_meta('_tramaco_guia'),
        'pdf' => facturacion_woodmart_pdf_view_url($order)
    ));
}

function facturacion_woodmart_force_script() {
    $url = plugins_url('tramaco-modal.js', __FILE__);
    echo '<style>.fw-tramaco-guia-link,.fw-tramaco-guia-link:visited,.woocommerce-orders-table a.fw-tramaco-guia-link{color:#1d4ed8!important;text-decoration:underline!important;font-weight:600!important;}.fw-tramaco-guia-link:hover{color:#1e40af!important;}</style>';
    echo '<script>window.FW_TRAMACO=' . wp_json_encode(array('ajax' => admin_url('admin-ajax.php'))) . ';</script>';
    echo '<script src="' . esc_url($url) . '?ver=4.9"></script>';
}

function facturacion_woodmart_ajax_admin_print() {
    if (!current_user_can('manage_woocommerce')) {
        wp_send_json_error();
    }
    $order_id = absint($_POST['order_id'] ?? 0);
    check_ajax_referer('fw_tramaco_print_' . $order_id, 'nonce');
    $order = wc_get_order($order_id);
    if (!$order) {
        wp_send_json_error();
    }
    if ($order->is_paid()) {
        facturacion_woodmart_generar_guia_tramaco($order);
        $order = wc_get_order($order_id);
    }
    $pdf_url = facturacion_woodmart_pdf_view_url($order);
    $pdf_path = $order->get_meta('_tramaco_pdf_path');
    $guia = $order->get_meta('_tramaco_guia');
    if ($order->get_meta('_tramaco_guia_email_enviado') !== 'si') {
        $enviado = facturacion_woodmart_enviar_guia_cliente($order, $guia, $pdf_path, $pdf_url);
        if ($enviado) {
            $order->update_meta_data('_tramaco_guia_email_enviado', 'si');
            $order->add_order_note('Primera impresion de guia: correo enviado a ' . $order->get_billing_email());
            $order->save();
        }
    }
    wp_send_json_success(array(
        'guia' => $guia,
        'pdf' => $pdf_url
    ));
}

function facturacion_woodmart_admin_list_column($columns) {
    $custom = array(
        'sap_estado' => 'Estado SAP',
        'sap_reenviar' => 'Reenviar SAP',
        'tramaco_estado' => 'Estado Guia',
        'tramaco_reenviar' => 'Generar Guia',
        'tramaco_guia' => 'Guia'
    );
    $totales = array();
    $origenes = array();
    foreach ($columns as $key => $label) {
        $txt = strtolower(trim(wp_strip_all_tags((string) $label)));
        if ($key === 'order_total' || $key === 'total' || $txt === 'total') {
            $totales[$key] = $label;
        } elseif ($key === 'origin' || $key === 'order_origin' || $key === 'order_attribution_origin' || strpos($txt, 'origen') !== false || strpos($txt, 'origin') !== false) {
            $origenes[$key] = $label;
        }
    }
    $saltar = $custom + $totales + $origenes;
    $new = array();
    foreach ($columns as $key => $label) {
        if (isset($saltar[$key])) {
            continue;
        }
        $new[$key] = $label;
        if ($key === 'order_status' || $key === 'status') {
            foreach ($totales as $mk => $ml) {
                $new[$mk] = $ml;
            }
            foreach ($origenes as $mk => $ml) {
                $new[$mk] = $ml;
            }
            foreach ($custom as $ck => $cl) {
                $new[$ck] = $cl;
            }
        }
    }
    foreach ($custom as $ck => $cl) {
        if (!isset($new[$ck])) {
            $new[$ck] = $cl;
        }
    }
    return $new;
}

function facturacion_woodmart_admin_list_column_content($column, $order) {
    if (is_numeric($order)) {
        $order = wc_get_order($order);
    }
    if ($column === 'sap_estado') {
        facturacion_woodmart_admin_sap_badge($order);
        return;
    }
    if ($column === 'sap_reenviar') {
        facturacion_woodmart_admin_sap_reenviar_button($order);
        return;
    }
    if ($column === 'tramaco_estado') {
        facturacion_woodmart_admin_tramaco_badge($order);
        return;
    }
    if ($column === 'tramaco_reenviar') {
        facturacion_woodmart_admin_tramaco_reenviar_button($order);
        return;
    }
    if ($column !== 'tramaco_guia') {
        return;
    }
    facturacion_woodmart_admin_print_guia_button($order);
}

function facturacion_woodmart_admin_list_column_legacy($column, $post_id) {
    $order = wc_get_order($post_id);
    if ($column === 'sap_estado') {
        facturacion_woodmart_admin_sap_badge($order);
        return;
    }
    if ($column === 'sap_reenviar') {
        facturacion_woodmart_admin_sap_reenviar_button($order);
        return;
    }
    if ($column === 'tramaco_estado') {
        facturacion_woodmart_admin_tramaco_badge($order);
        return;
    }
    if ($column === 'tramaco_reenviar') {
        facturacion_woodmart_admin_tramaco_reenviar_button($order);
        return;
    }
    if ($column !== 'tramaco_guia') {
        return;
    }
    facturacion_woodmart_admin_print_guia_button($order);
}

function facturacion_woodmart_admin_estado_chip($ok, $titulo, $respuesta) {
    $label = $ok ? 'Correcto' : 'Incorrecto';
    $bg = $ok ? '#d1fae5' : '#fee2e2';
    $fg = $ok ? '#065f46' : '#991b1b';
    $texto = $respuesta !== '' ? $respuesta : ($ok ? 'Sin respuesta guardada' : 'Sin detalle del error');
    echo '<button type="button" class="fw-respuesta-icon" data-title="' . esc_attr($titulo) . '" data-error="' . esc_attr($texto) . '" title="Ver respuesta" style="display:inline-block;padding:4px 10px;border:0;border-radius:12px;background:' . $bg . ';color:' . $fg . ';font-weight:600;cursor:pointer;line-height:1.4;">';
    echo esc_html($label);
    echo '</button>';
}

function facturacion_woodmart_admin_sap_badge($order) {
    if (!$order instanceof WC_Order) {
        echo '-';
        return;
    }
    $estado = facturacion_woodmart_sap_estado($order);
    if ($estado === 'si') {
        facturacion_woodmart_admin_estado_chip(true, 'Respuesta SAP', facturacion_woodmart_sap_respuesta($order));
        return;
    }
    if ($estado === 'no') {
        facturacion_woodmart_admin_estado_chip(false, 'Respuesta SAP', facturacion_woodmart_sap_respuesta($order));
        return;
    }
    echo '-';
}

function facturacion_woodmart_admin_sap_reenviar_button($order) {
    if (!$order instanceof WC_Order || facturacion_woodmart_sap_estado($order) === 'si') {
        echo '-';
        return;
    }
    $oid = $order->get_id();
    echo '<button type="button" class="button fw-sap-reenviar" data-order="' . esc_attr($oid) . '" data-nonce="' . esc_attr(wp_create_nonce('fw_sap_reenviar_' . $oid)) . '">Reenviar</button>';
}

function facturacion_woodmart_admin_tramaco_badge($order) {
    if (!$order instanceof WC_Order) {
        echo '-';
        return;
    }
    $estado = facturacion_woodmart_tramaco_estado($order);
    if ($estado === 'si') {
        facturacion_woodmart_admin_estado_chip(true, 'Respuesta Guia', facturacion_woodmart_tramaco_respuesta($order));
        return;
    }
    if ($estado === 'no') {
        facturacion_woodmart_admin_estado_chip(false, 'Respuesta Guia', facturacion_woodmart_tramaco_respuesta($order));
        return;
    }
    echo '-';
}

function facturacion_woodmart_admin_tramaco_reenviar_button($order) {
    if (!$order instanceof WC_Order || facturacion_woodmart_tramaco_estado($order) === 'si') {
        echo '-';
        return;
    }
    $oid = $order->get_id();
    echo '<button type="button" class="button fw-tramaco-reenviar" data-order="' . esc_attr($oid) . '" data-nonce="' . esc_attr(wp_create_nonce('fw_tramaco_reenviar_' . $oid)) . '">Generar</button>';
}

function facturacion_woodmart_admin_print_url($order) {
    return wp_nonce_url(add_query_arg(array('fw_tramaco_print' => $order->get_id()), admin_url('admin.php')), 'fw_tramaco_print_' . $order->get_id());
}

function facturacion_woodmart_admin_print_guia_button($order) {
    if (!$order instanceof WC_Order) {
        echo '-';
        return;
    }
    $pdf = facturacion_woodmart_pdf_view_url($order);
    $guia = $order->get_meta('_tramaco_guia');
    if (!$pdf && !$guia) {
        echo '-';
        return;
    }
    $texto = ($order->get_meta('_tramaco_guia_email_enviado') === 'si') ? 'Reimprimir' : 'Imprimir';
    echo '<a class="button fw-tramaco-open-modal" href="' . esc_url($pdf ?: '#') . '" data-order="' . esc_attr($order->get_id()) . '" data-nonce="' . esc_attr(wp_create_nonce('fw_tramaco_print_' . $order->get_id())) . '">' . esc_html($texto) . '</a>';
}

function facturacion_woodmart_admin_guia_pedido($order) {
    if (!$order instanceof WC_Order) {
        return;
    }
    $guia = $order->get_meta('_tramaco_guia');
    $pdf = facturacion_woodmart_pdf_view_url($order);
    echo '<p><strong>Estado SAP:</strong> ';
    facturacion_woodmart_admin_sap_badge($order);
    echo '</p>';
    if (facturacion_woodmart_sap_estado($order) !== 'si') {
        echo '<p>';
        facturacion_woodmart_admin_sap_reenviar_button($order);
        echo '</p>';
    }
    echo '<p><strong>Estado Guia:</strong> ';
    facturacion_woodmart_admin_tramaco_badge($order);
    echo '</p>';
    if (facturacion_woodmart_tramaco_estado($order) !== 'si') {
        echo '<p>';
        facturacion_woodmart_admin_tramaco_reenviar_button($order);
        echo '</p>';
    }
    echo '<p><strong>Guia Tramaco:</strong> ' . esc_html($guia ? $guia : '-') . '</p>';
    if ($pdf || $guia) {
        echo '<p>';
        facturacion_woodmart_admin_print_guia_button($order);
        echo '</p>';
    }
}

function facturacion_woodmart_admin_imprimir_guia() {
    if (empty($_GET['fw_tramaco_print'])) {
        return;
    }
    if (!current_user_can('manage_woocommerce')) {
        wp_die('No autorizado');
    }
    $order_id = absint($_GET['fw_tramaco_print']);
    check_admin_referer('fw_tramaco_print_' . $order_id);
    $order = wc_get_order($order_id);
    if (!$order) {
        wp_die('Pedido no encontrado');
    }
    if ($order->is_paid()) {
        facturacion_woodmart_generar_guia_tramaco($order);
        $order = wc_get_order($order_id);
    }
    $pdf_url = facturacion_woodmart_pdf_view_url($order);
    $pdf_path = $order->get_meta('_tramaco_pdf_path');
    $guia = $order->get_meta('_tramaco_guia');
    if ($order->get_meta('_tramaco_guia_email_enviado') !== 'si') {
        $enviado = facturacion_woodmart_enviar_guia_cliente($order, $guia, $pdf_path, $pdf_url);
        if ($enviado) {
            $order->update_meta_data('_tramaco_guia_email_enviado', 'si');
            $order->add_order_note('Primera impresion de guia: correo enviado a ' . $order->get_billing_email());
            $order->save();
        }
    }
    if ($pdf_url) {
        wp_redirect($pdf_url);
        exit;
    }
    wp_die('No hay PDF de guia para este pedido.');
}

function facturacion_woodmart_enviar_guia_cliente($order, $guia, $pdf_path, $pdf_url) {
    $to = $order->get_billing_email();
    if (!$to) {
        return false;
    }
    $nro = $order->get_order_number();
    $nombre = trim($order->get_billing_first_name() . ' ' . $order->get_billing_last_name());
    $subject = 'Guia de envio pedido #' . $nro;
    $body = '<p>Hola ' . esc_html($nombre) . ',</p>';
    $body .= '<p>Adjuntamos la guia de envio de su pedido <strong>#' . esc_html($nro) . '</strong>.</p>';
    if ($guia) {
        $body .= '<p>Numero de guia Tramaco: <strong>' . esc_html($guia) . '</strong></p>';
    }
    if ($pdf_url) {
        $body .= '<p><a href="' . esc_url($pdf_url) . '">Ver / descargar PDF</a></p>';
    }
    $from_email = get_option('woocommerce_email_from_address');
    if (!$from_email) {
        $from_email = get_option('admin_email');
    }
    $headers = array(
        'Content-Type: text/html; charset=UTF-8',
        'From: Termalimex <' . $from_email . '>'
    );
    $attachments = array();
    if ($pdf_path && file_exists($pdf_path)) {
        $attachments[] = $pdf_path;
    }
    $from_name = function () {
        return 'Termalimex';
    };
    $from_addr = function () use ($from_email) {
        return $from_email;
    };
    add_filter('wp_mail_from_name', $from_name, 99);
    add_filter('wp_mail_from', $from_addr, 99);
    $enviado = wp_mail($to, $subject, $body, $headers, $attachments);
    remove_filter('wp_mail_from_name', $from_name, 99);
    remove_filter('wp_mail_from', $from_addr, 99);
    return $enviado;
}

function facturacion_woodmart_guia_rastreo_url() {
    return 'https://www.tramaco.com.ec/rastreo.html';
}

function facturacion_woodmart_guia_rastreo_html($guia) {
    if (!$guia) {
        return '-';
    }
    return '<a class="fw-tramaco-guia-link" href="' . esc_url(facturacion_woodmart_guia_rastreo_url()) . '" target="_blank" rel="noopener" style="color:#1d4ed8;text-decoration:underline;font-weight:600;">' . esc_html($guia) . '</a>';
}

function facturacion_woodmart_account_orders_columns($columns) {
    $new = array();
    foreach ($columns as $key => $label) {
        if ($key === 'order-actions') {
            $new['fw_guia'] = 'Guia';
        }
        $new[$key] = $label;
    }
    if (!isset($new['fw_guia'])) {
        $new['fw_guia'] = 'Guia';
    }
    return $new;
}

function facturacion_woodmart_account_column_guia($order) {
    if (!$order instanceof WC_Order) {
        echo '-';
        return;
    }
    $guia = $order->get_meta('_tramaco_guia');
    echo $guia ? facturacion_woodmart_guia_rastreo_html($guia) : '-';
}

function facturacion_woodmart_account_order_actions($actions, $order) {
    if (!$order instanceof WC_Order) {
        return $actions;
    }
    $pdf = facturacion_woodmart_pdf_view_url($order);
    $guia = $order->get_meta('_tramaco_guia');
    if (!$pdf && !$guia) {
        return $actions;
    }
    $url = $pdf ?: '#';
    $url = add_query_arg(array(
        'fw_guia' => $order->get_id(),
        'key' => $order->get_order_key()
    ), $url);
    $actions['fw_imprimir_guia'] = array(
        'url' => $url,
        'name' => 'Imprimir guia'
    );
    return $actions;
}

function facturacion_woodmart_account_view_order_guia($order_id) {
    $order = wc_get_order($order_id);
    if (!$order instanceof WC_Order) {
        return;
    }
    $pdf = facturacion_woodmart_pdf_view_url($order);
    $guia = $order->get_meta('_tramaco_guia');
    if (!$pdf && !$guia) {
        return;
    }
    if ($guia) {
        echo '<p style="margin:16px 0;font-size:16px;"><strong>Numero de guia:</strong> ';
        echo facturacion_woodmart_guia_rastreo_html($guia);
        echo '</p>';
    }
    if ($pdf) {
        $url = $pdf ?: '#';
        echo '<p style="margin:16px 0;">';
        echo '<a class="button fw-tramaco-open-modal" href="' . esc_url($url) . '" data-order="' . esc_attr($order->get_id()) . '" data-key="' . esc_attr($order->get_order_key()) . '" data-customer="1">Imprimir guia</a>';
        echo '</p>';
    }
}
