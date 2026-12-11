package com.ec.untilitario;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class ModeloEstadisticaProducto {

    private String nombre;
    private BigDecimal cantidad = BigDecimal.ZERO;
    private BigDecimal total = BigDecimal.ZERO;
    private int porcentaje;

    public void calcularBarra(BigDecimal maximo) {
        BigDecimal max = maximo == null || maximo.compareTo(BigDecimal.ZERO) <= 0
                ? BigDecimal.ONE : maximo;
        porcentaje = total.multiply(BigDecimal.valueOf(100)).divide(max, 0, RoundingMode.HALF_UP).intValue();
        if (porcentaje < 0) {
            porcentaje = 0;
        }
        if (porcentaje > 100) {
            porcentaje = 100;
        }
    }

    public String getEstiloBarra() {
        return "width:" + porcentaje + "%";
    }

    public String getResumen() {
        return cantidad + "  |  $ " + total;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public BigDecimal getCantidad() {
        return cantidad;
    }

    public void setCantidad(BigDecimal cantidad) {
        this.cantidad = cantidad != null ? cantidad : BigDecimal.ZERO;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total != null ? total : BigDecimal.ZERO;
    }

    public int getPorcentaje() {
        return porcentaje;
    }
}
