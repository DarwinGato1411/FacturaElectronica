jQuery(document).ready(function ($) {

    const provinciaSelect = $("#billing_provincia");
    const cantonSelect    = $("#billing_canton");
    const parroquiaSelect = $("#billing_parroquia");

    console.log("?? Cargando ubicaciones Tramaco...");

    $.ajax({
        url: RG_TRAMACO.url,
        method: "POST",
        data: {
            action: "rg_tramaco_load_data"
        },
        success: function (response) {

            console.log("?? Respuesta Tramaco:", response);

            if (!response.success) {
                console.error("? Error API Tramaco:", response.data);
                return;
            }

            const provincias = response.data.provincias;

            provinciaSelect.html('<option value="">Seleccione una provincia</option>');
            cantonSelect.html('<option value="">Seleccione un canton</option>');
            parroquiaSelect.html('<option value="">Seleccione una parroquia</option>');

            // Llenar provincias
            provincias.forEach(p => {
                provinciaSelect.append(`<option value="${p.id}">${p.nombre}</option>`);
            });

            // Evento provincia
            provinciaSelect.off("change").on("change", function () {

                let provinciaId = $(this).val();
                let provincia = provincias.find(p => p.id == provinciaId);

                cantonSelect.html('<option value="">Seleccione un canton</option>');
                parroquiaSelect.html('<option value="">Seleccione una parroquia</option>');

                if (!provincia) return;

                provincia.cantones.forEach(c => {
                    cantonSelect.append(`<option value="${c.id}">${c.nombre}</option>`);
                });

                $(document.body).trigger("update_checkout");
            });

            // Evento cantón
            cantonSelect.off("change").on("change", function () {

                let provinciaId = provinciaSelect.val();
                let cantonId = $(this).val();

                let provincia = provincias.find(p => p.id == provinciaId);
                if (!provincia) return;

                let canton = provincia.cantones.find(c => c.id == cantonId);

                parroquiaSelect.html('<option value="">Seleccione una parroquia</option>');

                if (!canton) return;

                canton.parroquias.forEach(pa => {
                    parroquiaSelect.append(`<option value="${pa.id}">${pa.nombre}</option>`);
                });

                $(document.body).trigger("update_checkout");
            });

            // Evento parroquia
            parroquiaSelect.off("change").on("change", function () {
                $(document.body).trigger("update_checkout");
            });

        },
        error: function (err) {
            console.error("? Error AJAX:", err);
        }
    });

});