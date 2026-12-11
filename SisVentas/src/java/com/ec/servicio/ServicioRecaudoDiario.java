package com.ec.servicio;

import com.ec.untilitario.ModeloRecaudoDiario;
import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.persistence.EntityManager;
import javax.persistence.Query;

public class ServicioRecaudoDiario {

    private static BigDecimal decimal(Object valor) {
        if (valor == null) {
            return BigDecimal.ZERO;
        }
        if (valor instanceof BigDecimal) {
            return (BigDecimal) valor;
        }
        return new BigDecimal(valor.toString());
    }

    private static int entero(Object valor) {
        if (valor == null) {
            return 0;
        }
        if (valor instanceof Number) {
            return ((Number) valor).intValue();
        }
        try {
            return Integer.parseInt(valor.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public List<ModeloRecaudoDiario> recaudadoPorDia(Date inicio, Date fin) {
        Map<String, ModeloRecaudoDiario> mapa = new TreeMap<String, ModeloRecaudoDiario>(Collections.reverseOrder());
        SimpleDateFormat dia = new SimpleDateFormat("yyyy-MM-dd");
        SimpleDateFormat mostrar = new SimpleDateFormat("dd/MM/yyyy");
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            Query q = em.createNativeQuery(
                    "SELECT CAST(f.fac_fecha AS date), "
                    + "COALESCE(SUM(f.valor_comprobante), 0), "
                    + "COALESCE(SUM(f.valor_efectivo), 0), "
                    + "COUNT(*) "
                    + "FROM factura f "
                    + "WHERE ((f.fac_tipo = 'FACT' AND f.fac_numero > 0) OR f.fac_tipo = 'NTV') "
                    + "AND f.fac_fecha BETWEEN ?1 AND ?2 "
                    + "GROUP BY CAST(f.fac_fecha AS date) "
                    + "ORDER BY CAST(f.fac_fecha AS date) DESC");
            q.setParameter(1, inicio);
            q.setParameter(2, fin);
            List<?> filas = q.getResultList();
            em.getTransaction().commit();
            for (Object item : filas) {
                Object[] row = (Object[]) item;
                if (row[0] == null) {
                    continue;
                }
                Date fechaDoc = (Date) row[0];
                String clave = dia.format(fechaDoc);
                ModeloRecaudoDiario modelo = mapa.get(clave);
                if (modelo == null) {
                    modelo = new ModeloRecaudoDiario();
                    try {
                        modelo.setFecha(dia.parse(clave));
                    } catch (ParseException e) {
                        modelo.setFecha(fechaDoc);
                    }
                    modelo.setFechaTexto(mostrar.format(modelo.getFecha()));
                    mapa.put(clave, modelo);
                }
                modelo.setTransferencia(modelo.getTransferencia().add(decimal(row[1])));
                modelo.setEfectivo(modelo.getEfectivo().add(decimal(row[2])));
                modelo.setDocumentos(modelo.getDocumentos() + entero(row[3]));
                modelo.recalcularTotal();
            }
        } catch (Exception e) {
            System.out.println("Error recaudo diario " + e.getMessage());
            e.printStackTrace();
        } finally {
            em.close();
        }
        return new ArrayList<ModeloRecaudoDiario>(mapa.values());
    }

    public List<ModeloRecaudoDiario> recaudadoPorMes(Date inicio, Date fin) {
        List<ModeloRecaudoDiario> lista = new ArrayList<ModeloRecaudoDiario>();
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            Query q = em.createNativeQuery(
                    "SELECT to_char(f.fac_fecha, 'YYYY-MM'), "
                    + "COALESCE(SUM(f.valor_comprobante), 0), "
                    + "COALESCE(SUM(f.valor_efectivo), 0), "
                    + "COUNT(*) "
                    + "FROM factura f "
                    + "WHERE ((f.fac_tipo = 'FACT' AND f.fac_numero > 0) OR f.fac_tipo = 'NTV') "
                    + "AND f.fac_fecha BETWEEN ?1 AND ?2 "
                    + "GROUP BY to_char(f.fac_fecha, 'YYYY-MM') "
                    + "ORDER BY to_char(f.fac_fecha, 'YYYY-MM')");
            q.setParameter(1, inicio);
            q.setParameter(2, fin);
            List<?> filas = q.getResultList();
            em.getTransaction().commit();
            BigDecimal max = BigDecimal.ZERO;
            for (Object item : filas) {
                Object[] row = (Object[]) item;
                ModeloRecaudoDiario modelo = new ModeloRecaudoDiario();
                modelo.setFechaTexto(row[0] == null ? "" : String.valueOf(row[0]));
                modelo.setTransferencia(decimal(row[1]));
                modelo.setEfectivo(decimal(row[2]));
                modelo.setDocumentos(entero(row[3]));
                modelo.recalcularTotal();
                lista.add(modelo);
                if (modelo.getTotal().compareTo(max) > 0) {
                    max = modelo.getTotal();
                }
            }
            for (ModeloRecaudoDiario modelo : lista) {
                modelo.calcularBarras(max);
            }
        } catch (Exception e) {
            System.out.println("Error recaudo mensual " + e.getMessage());
            e.printStackTrace();
        } finally {
            em.close();
        }
        return lista;
    }
}
