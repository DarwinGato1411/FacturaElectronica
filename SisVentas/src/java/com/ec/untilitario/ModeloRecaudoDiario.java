package com.ec.untilitario;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;

public class ModeloRecaudoDiario {

    private Date fecha;
    private String fechaTexto;
    private BigDecimal transferencia = BigDecimal.ZERO;
    private BigDecimal efectivo = BigDecimal.ZERO;
    private BigDecimal total = BigDecimal.ZERO;
    private int documentos;
    private int porcentajeTransferencia;
    private int porcentajeEfectivo;

    public void recalcularTotal() {
        BigDecimal trans = transferencia == null ? BigDecimal.ZERO : transferencia;
        BigDecimal efe = efectivo == null ? BigDecimal.ZERO : efectivo;
        total = trans.add(efe);
    }

    public void calcularBarras(BigDecimal maximo) {
        BigDecimal max = maximo == null || maximo.compareTo(BigDecimal.ZERO) <= 0
                ? BigDecimal.ONE : maximo;
        porcentajeTransferencia = getTransferencia().multiply(BigDecimal.valueOf(100)).divide(max, 0, RoundingMode.HALF_UP).intValue();
        porcentajeEfectivo = getEfectivo().multiply(BigDecimal.valueOf(100)).divide(max, 0, RoundingMode.HALF_UP).intValue();
        if (porcentajeTransferencia < 0) {
            porcentajeTransferencia = 0;
        }
        if (porcentajeEfectivo < 0) {
            porcentajeEfectivo = 0;
        }
        if (porcentajeTransferencia > 100) {
            porcentajeTransferencia = 100;
        }
        if (porcentajeEfectivo > 100) {
            porcentajeEfectivo = 100;
        }
    }

    public String getEstiloBarraTransferencia() {
        return "width:" + porcentajeTransferencia + "%";
    }

    public String getEstiloBarraEfectivo() {
        return "width:" + porcentajeEfectivo + "%";
    }

    public String getResumen() {
        return "Transf. " + getTransferencia() + "   Efec. " + getEfectivo();
    }

    public Date getFecha() {
        return fecha;
    }

    public void setFecha(Date fecha) {
        this.fecha = fecha;
    }

    public String getFechaTexto() {
        return fechaTexto;
    }

    public void setFechaTexto(String fechaTexto) {
        this.fechaTexto = fechaTexto;
    }

    public BigDecimal getTransferencia() {
        return transferencia == null ? BigDecimal.ZERO : transferencia;
    }

    public void setTransferencia(BigDecimal transferencia) {
        this.transferencia = transferencia;
    }

    public BigDecimal getEfectivo() {
        return efectivo == null ? BigDecimal.ZERO : efectivo;
    }

    public void setEfectivo(BigDecimal efectivo) {
        this.efectivo = efectivo;
    }

    public BigDecimal getTotal() {
        return total == null ? BigDecimal.ZERO : total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public int getDocumentos() {
        return documentos;
    }

    public void setDocumentos(int documentos) {
        this.documentos = documentos;
    }
}
