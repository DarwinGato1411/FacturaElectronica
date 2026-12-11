/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package com.ec.untilitario;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 *
 * @author Darwin
 */
public class ParametroLote {
    private Date inicio;
    private Date fin;
    private List<Integer> idsFacturas = new ArrayList<Integer>();

    public ParametroLote() {
    }

    public ParametroLote(Date inicio, Date fin) {
        this.inicio = inicio;
        this.fin = fin;
    }

    public ParametroLote(Date inicio, Date fin, List<Integer> idsFacturas) {
        this.inicio = inicio;
        this.fin = fin;
        if (idsFacturas != null) {
            this.idsFacturas = idsFacturas;
        }
    }

    public Date getInicio() {
        return inicio;
    }

    public void setInicio(Date inicio) {
        this.inicio = inicio;
    }

    public Date getFin() {
        return fin;
    }

    public void setFin(Date fin) {
        this.fin = fin;
    }

    public List<Integer> getIdsFacturas() {
        return idsFacturas;
    }

    public void setIdsFacturas(List<Integer> idsFacturas) {
        this.idsFacturas = idsFacturas != null ? idsFacturas : new ArrayList<Integer>();
    }
    
}
