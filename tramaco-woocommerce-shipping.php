<?php
/*
Plugin Name: Tramaco Calculo de Envio 
Description: Calculo dinamico de envio Tramaco (sin zonas, con control de parroquia)
Version: 5.0
Author: Darwin Morocho
*/

if (!defined('ABSPATH')) exit;

class Tramaco_Shipping_PRO {

    public function __construct() {



        error_log("?? [TRAMACO PRO] Plugin iniciado");

        /* =========================================================
         * PARROQUIA POR DEFECTO = 0
         * ========================================================= */
        add_action('wp_loaded', function () {

            if (is_checkout() && WC()->session && !WC()->session->get('billing_parroquia')) {
                WC()->session->set('billing_parroquia', 0);
                error_log("?? [TRAMACO PRO] Parroquia inicializada en 0");
            }


	if (WC()->session) {

    	WC()->session->set('billing_parroquia', 0);

    	WC()->session->set('tramaco_iva_envio', 0);

	}      
	 });







        add_action('wp_ajax_tramaco_guardar_parroquia', [$this, 'guardar_parroquia']);
        add_action('wp_ajax_nopriv_tramaco_guardar_parroquia', [$this, 'guardar_parroquia']);

        add_filter('woocommerce_cart_needs_shipping', '__return_true');
        add_filter('woocommerce_cart_needs_shipping_address', '__return_true');

        add_filter('woocommerce_package_rates', [$this, 'modificar_tarifas'], 9999, 2);


        add_action('woocommerce_checkout_update_order_review', function () {

            if (WC()->session) {
                WC()->session->set('tramaco_calculado', false);
                WC()->session->set('shipping_for_package_0', null);
            }

            error_log("?? [TRAMACO PRO] reset checkout");
        });

        add_action('wp_footer', [$this, 'script_checkout']);





    }









    /* =========================================================
     * GUARDAR PARROQUIA
     * ========================================================= */
    public function guardar_parroquia() {

        if (!WC()->session) {
            wp_send_json_error("No session");
            return;
        }

        $parroquia = sanitize_text_field($_POST['parroquia'] ?? '0');

        if (empty($parroquia)) {
            $parroquia = 0;
        }

        WC()->session->set('billing_parroquia', $parroquia);
        WC()->session->set('tramaco_calculado', false);
        WC()->session->set('shipping_for_package_0', null);
	//WC()->session->set('tramaco_iva_envio', 0);

        if (WC()->customer) {
            WC()->customer->update_meta_data('billing_parroquia', $parroquia);
            WC()->customer->save();
        }

        error_log("?? [TRAMACO PRO] Parroquia guardada: " . $parroquia);

if (WC()->cart) {
    WC()->cart->calculate_shipping();
    WC()->cart->calculate_totals();
}



        wp_send_json_success();
    }

    /* =========================================================
     * MODIFICAR TARIFAS
     * ========================================================= */
    public function modificar_tarifas($rates, $package) {

        error_log("?? [TRAMACO PRO] package_rates ejecutado");

        $parroquia = WC()->session->get('billing_parroquia');

        if (empty($parroquia) || $parroquia == 0) {
          

    foreach ($rates as $rate_id => $rate) {

        $rates[$rate_id]->label = 'Tramaco';
	


        $rates[$rate_id]->cost = 0;

        $rates[$rate_id]->taxes = [];
	

        $rates[$rate_id]->tax_status = 'none';
    	}

    		error_log("TRAMACO: parroquia no seleccionada");

  	  	return $rates;       
 	}

        if (WC()->session->get('tramaco_calculado') === true) {
            return $rates;
        }

        $precio = $this->tramaco_obtener_precio_envio();
	error_log("PRECIO RRRR". $precio);

        if (!$precio) {

	 
            error_log("?? [TRAMACO PRO] No se obtuvo precio Tramaco");
	error_log("RATES JSON: " . json_encode($rates));
	    error_log("RATES TTTTT:\n" . print_r($rates, true));
$rates[$rate_id]->cost = 0;
            return $rates;
        }

        foreach ($rates as $rate_id => $rate) {

            error_log("?? [TRAMACO PRO] Modificando rate: " . $rate_id);

            $rates[$rate_id]->cost = $precio;
            $rates[$rate_id]->taxes = [];
    // Marca el envío como sin impuestos
    $rates[$rate_id]->tax_status = 'none';
        }

        WC()->session->set('tramaco_calculado', true);

        return $rates;
    }

    /* =========================================================
     * PESO TOTAL
     * ========================================================= */
    private function get_peso_total() {

        $peso_total = 0;

        foreach (WC()->cart->get_cart() as $item) {
            $product = $item['data'];
            $peso = floatval($product->get_weight());
	    error_log("PESO " .$peso);
            $peso_total += $peso * $item['quantity'];
		error_log("cantidad " . $item['quantity']);


        }

        if ($peso_total <= 0) $peso_total = 1;
        
        return $peso_total;
    }

    /* =========================================================
     * TOKEN TRAMACO
     * ========================================================= */
    private function tramaco_get_token() {

        $response = wp_remote_post(
            'http://181.39.93.44:8282/dmz-tramaco-comercial-ws/webresources/usuario/autenticar',
            [
                'method' => 'POST',
                'headers' => ['Content-Type' => 'application/json'],
                'body' => json_encode([
                    'login' => '1790162524001',
                    'password' => 'TER.154879.il'
                ])
            ]
        );

        if (is_wp_error($response)) {
            error_log("? [TRAMACO PRO] Error token: " . $response->get_error_message());
            return false;
        }

        $data = json_decode(wp_remote_retrieve_body($response), true);

        $token = $data['salidaAutenticarUsuarioJWTWs']['token'] ?? false;

        error_log("?? [TRAMACO PRO] Token obtenido: " . ($token ? "OK" : "FAIL"));

        return $token;
    }

    /* =========================================================
     * API TRAMACO
     * ========================================================= */
    private function tramaco_obtener_precio_envio() {

        $parroquia_dest = WC()->session->get('billing_parroquia');

        if (empty($parroquia_dest) || $parroquia_dest == 0) {
            error_log("?? [TRAMACO] Parroquia no seleccionada");
            return false;
        }

        $token = $this->tramaco_get_token();

        if (!$token) {
            error_log("? [TRAMACO] Sin token");
            return false;
        }

        $peso_total = $this->get_peso_total();
 	if ($peso_total <= 50) {
   		 $parProducto = 36;
	} else {
    		$parProducto = 1;
	}
	

        $body = [
            "codParroquiaRemit" => "317",
            "lstCargaDestino" => [[
                "carga" => [
                    "bultos" => "1",
                    "contrato" => "7514",
                  //  "localidad" => "21131",
                    "peso" => strval($peso_total),
                    "producto" => $parProducto
                ],
                "codParroquiaDest" => $parroquia_dest,
                "id" => "9596"
            ]]
        ];

        error_log("?? [TRAMACO PRO] Request: " . json_encode($body));

        $response = wp_remote_post(
            'http://181.39.93.44:8282/dmz-tramaco-comercial-ws/webresources/guiaTk/calcularPrecio',
            [
                'method' => 'POST',
                'headers' => [
                    'Content-Type' => 'application/json',
                    'Authorization' => $token
                ],
                'body' => json_encode($body)
            ]
        );

        if (is_wp_error($response)) {
            error_log("? [TRAMACO] Error API: " . $response->get_error_message());
            return false;
        }

        $data = json_decode(wp_remote_retrieve_body($response), true);

        error_log("?? [TRAMACO PRO] Response: " . json_encode($data));
 	$precio_tramaco = $data['salidaCalcularPrecioGuiaWs']['lstGuias'][0]['totalCalculado'] ?? 0;

	// +10%
	$precio_tramaco = $precio_tramaco * 1.10;

	
	// redondeo hacia arriba
	$precio_tramaco = ceil($precio_tramaco);        

	$iva_envio = round($precio_tramaco * 0.15, 2);
	
	//$iva_envio = 0;
	WC()->session->set(
   	 'tramaco_iva_envio',
  	  $iva_envio
	);
	error_log("PRECIO TRAMACO: " . $precio_tramaco);

	error_log("IVA ENVIO: " . $iva_envio);
	$precio_tramaco=round($iva_envio+$precio_tramaco, 2);

	return $precio_tramaco;
    }




    /* =========================================================
     * SCRIPT CHECKOUT
     * ========================================================= */
    public function script_checkout() {

        if (!is_checkout()) return;
        ?>

	<script>
	jQuery(function($){

   	 $(document).on("change", 'select[name="billing_parroquia"]', function () {

        let parroquia = $(this).val();

        console.log("?? Parroquia seleccionada:", parroquia);

        $.post("<?php echo admin_url('admin-ajax.php'); ?>", {
            action: "tramaco_guardar_parroquia",
            parroquia: parroquia
        }, function () {

            $('body').trigger('update_checkout');
        });
    });

	});
	</script>

        <?php
    }
}

new Tramaco_Shipping_PRO();