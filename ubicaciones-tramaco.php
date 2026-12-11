<?php
/*
Plugin Name: Ubicaciones Tramaco Checkout
Description: Carga provincias, cantones y parroquias desde Tramaco con autenticación automática (token).
Version: 1.3
Author: RobotGenius
*/

if (!defined('ABSPATH')) exit;

class RG_Ubicaciones_Tramaco {

    private $api_url_data  = "http://181.39.93.44:8282/dmz-tramaco-comercial-ws/webresources/ubicacionGeografica/consultar";
    private $api_url_token = "http://181.39.93.44:8282/dmz-tramaco-comercial-ws/webresources/usuario/autenticar";

    public function __construct() {

        add_filter('woocommerce_checkout_fields', [$this, 'add_custom_fields']);
        add_action('wp_enqueue_scripts', [$this, 'enqueue_scripts']);

        // AJAX ENDPOINT
        add_action('wp_ajax_rg_tramaco_load_data', [$this, 'load_data']);
        add_action('wp_ajax_nopriv_rg_tramaco_load_data', [$this, 'load_data']);

        // GUARDAR PARROQUIA EN SESIÓN
        add_action('woocommerce_checkout_update_order_review', [$this, 'save_location_to_session']);
    }

    /** ===========================================================
     *  GUARDAR PROVINCIA, CANTÓN Y PARROQUIA EN SESIÓN
     *  =========================================================== */
    public function save_location_to_session($post_data) {

        parse_str($post_data, $data);

        if (isset($data['billing_provincia'])) {
            WC()->session->set('billing_provincia', $data['billing_provincia']);
            error_log("?? Provincia guardada sesión: " . $data['billing_provincia']);
        }

        if (isset($data['billing_canton'])) {
            WC()->session->set('billing_canton', $data['billing_canton']);
            error_log("?? Cantón guardado sesión: " . $data['billing_canton']);
        }

        if (isset($data['billing_parroquia'])) {
            WC()->session->set('billing_parroquia', $data['billing_parroquia']);
            error_log("?? Parroquia guardada sesión: " . $data['billing_parroquia']);
        }
    }

    /** ===========================================================
     *  OBTENER TOKEN TRAMACO
     *  =========================================================== */
    private function get_token() {

        $args = [
            'method'  => 'POST',
            'headers' => ['Content-Type' => 'application/json'],
            'body'    => json_encode([
                'login'    => '1790162524001',
                'password' => 'TER.154879.il'
            ]),
            'timeout' => 20
        ];

        $response = wp_remote_post($this->api_url_token, $args);

        if (is_wp_error($response)) {
            error_log("? Error token Tramaco: " . $response->get_error_message());
            return false;
        }

        $status = wp_remote_retrieve_response_code($response);
        $body   = wp_remote_retrieve_body($response);

        if ($status !== 200) {
            error_log("? HTTP Token Tramaco: $status");
            return false;
        }

        $token_data = json_decode($body, true);

        if (!isset($token_data['salidaAutenticarUsuarioJWTWs']['token'])) {
            error_log("? Token no encontrado en respuesta Tramaco");
            return false;
        }

        return $token_data['salidaAutenticarUsuarioJWTWs']['token'];
    }

    /** ===========================================================
     *  CARGAR UBICACIONES VIA AJAX
     *  =========================================================== */
    public function load_data() {

        $token = $this->get_token();

        if (!$token) {
            wp_send_json_error("No se pudo obtener token Tramaco.");
        }

        $response = wp_remote_get($this->api_url_data, [
            'headers' => ['Authorization' => $token],
            'timeout' => 20
        ]);

        if (is_wp_error($response)) {
            wp_send_json_error("Error de conexión Tramaco.");
        }

        $status = wp_remote_retrieve_response_code($response);

        if ($status !== 200) {
            wp_send_json_error("Error HTTP Tramaco: $status");
        }

        $body = json_decode(wp_remote_retrieve_body($response), true);

        if (!$body || !isset($body['provincias'])) {
            wp_send_json_error("Respuesta inválida de Tramaco.");
        }

        wp_send_json_success($body);
    }

    /** ===========================================================
     *  CAMPOS DINÁMICOS EN CHECKOUT
     *  =========================================================== */
    public function add_custom_fields($fields) {

        $fields['billing']['billing_provincia'] = [
            'type'     => 'select',
            'required' => true,
            'label'    => 'Provincia',
            'options'  => ['' => 'Seleccione una provincia'],
            'priority' => 50
        ];

        $fields['billing']['billing_canton'] = [
            'type'     => 'select',
            'required' => true,
            'label'    => 'Canton',
            'options'  => ['' => 'Seleccione un canton'],
            'priority' => 51
        ];

        $fields['billing']['billing_parroquia'] = [
            'type'     => 'select',
            'required' => true,
            'label'    => 'Parroquia',
            'options'  => ['' => 'Seleccione una parroquia'],
            'priority' => 52
        ];

        return $fields;
    }

    /** ===========================================================
     *  INCLUIR JS
     *  =========================================================== */
    public function enqueue_scripts() {
        if (is_checkout()) {

            wp_enqueue_script(
                'rg-ubicaciones-tramaco',
                plugin_dir_url(__FILE__) . 'ubicaciones.js',
                ['jquery'],
                '1.3',
                true
            );

            wp_localize_script('rg-ubicaciones-tramaco', 'RG_TRAMACO', [
                'url' => admin_url('admin-ajax.php')
            ]);
        }
    }
}

new RG_Ubicaciones_Tramaco();