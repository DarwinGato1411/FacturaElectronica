package com.ec.untilitario;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class ModeloEstadisticaPeriodo {

    private String periodo;
    private BigDecimal ventas = BigDecimal.ZERO;
    private BigDecimal compras = BigDecimal.ZERO;
    private int porcentajeVentas;
    private int porcentajeCompras;

    public void calcularBarras(BigDecimal maximo) {
        BigDecimal max = maximo == null || maximo.compareTo(BigDecimal.ZERO) <= 0
                ? BigDecimal.ONE : maximo;
        porcentajeVentas = ventas.multiply(BigDecimal.valueOf(100)).divide(max, 0, RoundingMode.HALF_UP).intValue();
        porcentajeCompras = compras.multiply(BigDecimal.valueOf(100)).divide(max, 0, RoundingMode.HALF_UP).intValue();
        if (porcentajeVentas < 0) {
            porcentajeVentas = 0;
        }
        if (porcentajeCompras < 0) {
            porcentajeCompras = 0;
        }
        if (porcentajeVentas > 100) {
            porcentajeVentas = 100;
        }
        if (porcentajeCompras > 100) {
            porcentajeCompras = 100;
        }
    }

    public String getEstiloBarraVentas() {
        return "width:" + porcentajeVentas + "%";
    }

    public String getEstiloBarraCompras() {
        return "width:" + porcentajeCompras + "%";
    }

    public String getResumen() {
        return "V " + ventas + "   C " + compras;
    }

    public String getPeriodo() {
        return periodo;
    }

    public void setPeriodo(String periodo) {
        this.periodo = periodo;
    }

    public BigDecimal getVentas() {
        return ventas;
    }

    public void setVentas(BigDecimal ventas) {
        this.ventas = ventas != null ? ventas : BigDecimal.ZERO;
    }

    public BigDecimal getCompras() {
        return compras;
    }

    public void setCompras(BigDecimal compras) {
        this.compras = compras != null ? compras : BigDecimal.ZERO;
    }

    public int getPorcentajeVentas() {
        return porcentajeVentas;
    }

    public int getPorcentajeCompras() {
        return porcentajeCompras;
    }
}
