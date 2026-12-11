package com.ec.servicio;

import com.ec.untilitario.ModeloEstadisticaPeriodo;
import com.ec.untilitario.ModeloEstadisticaProducto;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.EntityManager;
import javax.persistence.Query;

public class ServicioEstadisticaDashboard {

    private static final String FILTRO_FACTURA
            = "((f.facTipo = 'FACT' AND f.facNumero > 0) OR f.facTipo = 'NTV') ";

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

    public BigDecimal[] totalesVenta(Date inicio, Date fin) {
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            Query q = em.createQuery(
                    "SELECT SUM(f.facTotal), COUNT(f), "
                    + "SUM(CASE WHEN f.facTipo = 'FACT' AND f.estadosri = 'AUTORIZADO' THEN 1 ELSE 0 END), "
                    + "SUM(CASE WHEN f.facTipo = 'FACT' AND f.estadosri = 'AUTORIZADO' THEN f.facTotal ELSE 0 END), "
                    + "SUM(CASE WHEN f.facTipo = 'FACT' AND (f.estadosri IS NULL OR f.estadosri <> 'AUTORIZADO') THEN 1 ELSE 0 END), "
                    + "SUM(CASE WHEN f.facTipo = 'FACT' AND (f.estadosri IS NULL OR f.estadosri <> 'AUTORIZADO') THEN f.facTotal ELSE 0 END), "
                    + "SUM(CASE WHEN f.facTipo = 'NTV' THEN 1 ELSE 0 END), "
                    + "SUM(CASE WHEN f.facTipo = 'NTV' THEN f.facTotal ELSE 0 END), "
                    + "SUM(f.facSaldo) "
                    + "FROM Factura f "
                    + "WHERE " + FILTRO_FACTURA
                    + "AND f.facFecha BETWEEN :inicio AND :fin");
            q.setParameter("inicio", inicio);
            q.setParameter("fin", fin);
            Object[] row = (Object[]) q.getSingleResult();
            em.getTransaction().commit();
            return new BigDecimal[]{
                decimal(row[0]),
                BigDecimal.valueOf(entero(row[1])),
                BigDecimal.valueOf(entero(row[2])),
                decimal(row[3]),
                BigDecimal.valueOf(entero(row[4])),
                decimal(row[5]),
                BigDecimal.valueOf(entero(row[6])),
                decimal(row[7]),
                decimal(row[8])
            };
        } catch (Exception e) {
            System.out.println("Error estadistica ventas " + e.getMessage());
            e.printStackTrace();
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        } finally {
            em.close();
        }
    }

    public BigDecimal[] totalesCompra(Date inicio, Date fin) {
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            Query q = em.createQuery(
                    "SELECT SUM(c.cabTotal), COUNT(c) FROM CabeceraCompra c "
                    + "WHERE c.cabFecha BETWEEN :inicio AND :fin");
            q.setParameter("inicio", inicio);
            q.setParameter("fin", fin);
            Object[] row = (Object[]) q.getSingleResult();
            em.getTransaction().commit();
            return new BigDecimal[]{decimal(row[0]), BigDecimal.valueOf(entero(row[1]))};
        } catch (Exception e) {
            System.out.println("Error estadistica compras " + e.getMessage());
            e.printStackTrace();
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
        } finally {
            em.close();
        }
    }

    public List<ModeloEstadisticaPeriodo> ventasComprasPorMes(Date inicio, Date fin) {
        Map<String, ModeloEstadisticaPeriodo> mapa = new LinkedHashMap<String, ModeloEstadisticaPeriodo>();
        SimpleDateFormat ym = new SimpleDateFormat("yyyy-MM");
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            Query qv = em.createQuery(
                    "SELECT f.facFecha, SUM(f.facTotal) FROM Factura f "
                    + "WHERE " + FILTRO_FACTURA
                    + "AND f.facFecha BETWEEN :inicio AND :fin "
                    + "GROUP BY f.facFecha");
            qv.setParameter("inicio", inicio);
            qv.setParameter("fin", fin);
            List<?> ventas = qv.getResultList();
            for (Object item : ventas) {
                Object[] row = (Object[]) item;
                if (row[0] == null) {
                    continue;
                }
                String periodo = ym.format((Date) row[0]);
                ModeloEstadisticaPeriodo m = obtener(mapa, periodo);
                m.setVentas(m.getVentas().add(decimal(row[1])));
            }
            Query qc = em.createQuery(
                    "SELECT c.cabFecha, SUM(c.cabTotal) FROM CabeceraCompra c "
                    + "WHERE c.cabFecha BETWEEN :inicio AND :fin "
                    + "GROUP BY c.cabFecha");
            qc.setParameter("inicio", inicio);
            qc.setParameter("fin", fin);
            List<?> compras = qc.getResultList();
            for (Object item : compras) {
                Object[] row = (Object[]) item;
                if (row[0] == null) {
                    continue;
                }
                String periodo = ym.format((Date) row[0]);
                ModeloEstadisticaPeriodo m = obtener(mapa, periodo);
                m.setCompras(m.getCompras().add(decimal(row[1])));
            }
            em.getTransaction().commit();
        } catch (Exception e) {
            System.out.println("Error estadistica mensual " + e.getMessage());
            e.printStackTrace();
        } finally {
            em.close();
        }
        List<ModeloEstadisticaPeriodo> lista = new ArrayList<ModeloEstadisticaPeriodo>(mapa.values());
        BigDecimal max = BigDecimal.ZERO;
        for (ModeloEstadisticaPeriodo item : lista) {
            if (item.getVentas().compareTo(max) > 0) {
                max = item.getVentas();
            }
            if (item.getCompras().compareTo(max) > 0) {
                max = item.getCompras();
            }
        }
        for (ModeloEstadisticaPeriodo item : lista) {
            item.calcularBarras(max);
        }
        return lista;
    }

    public List<ModeloEstadisticaProducto> topProductosVenta(Date inicio, Date fin) {
        List<ModeloEstadisticaProducto> lista = new ArrayList<ModeloEstadisticaProducto>();
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            Query q = em.createQuery(
                    "SELECT COALESCE(p.prodNombre, d.detDescripcion), SUM(d.detCantidad), SUM(d.detTotal) "
                    + "FROM DetalleFactura d LEFT JOIN d.idProducto p "
                    + "WHERE ((d.idFactura.facTipo = 'FACT' AND d.idFactura.facNumero > 0) OR d.idFactura.facTipo = 'NTV') "
                    + "AND d.idFactura.facFecha BETWEEN :inicio AND :fin "
                    + "GROUP BY p.prodNombre, d.detDescripcion "
                    + "ORDER BY SUM(d.detTotal) DESC");
            q.setParameter("inicio", inicio);
            q.setParameter("fin", fin);
            q.setMaxResults(8);
            List<?> filas = q.getResultList();
            em.getTransaction().commit();
            BigDecimal max = BigDecimal.ZERO;
            for (Object item : filas) {
                Object[] row = (Object[]) item;
                ModeloEstadisticaProducto m = new ModeloEstadisticaProducto();
                m.setNombre(row[0] != null ? String.valueOf(row[0]) : "");
                m.setCantidad(decimal(row[1]));
                m.setTotal(decimal(row[2]));
                lista.add(m);
                if (m.getTotal().compareTo(max) > 0) {
                    max = m.getTotal();
                }
            }
            for (ModeloEstadisticaProducto m : lista) {
                m.calcularBarra(max);
            }
        } catch (Exception e) {
            System.out.println("Error estadistica productos " + e.getMessage());
            e.printStackTrace();
        } finally {
            em.close();
        }
        return lista;
    }

    public BigDecimal[] totalesFacturas(Date inicio, Date fin) {
        return totalesPorTipo(inicio, fin, true);
    }

    public BigDecimal[] totalesProformas(Date inicio, Date fin) {
        return totalesPorTipo(inicio, fin, false);
    }

    private BigDecimal[] totalesPorTipo(Date inicio, Date fin, boolean facturas) {
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            String sql = facturas
                    ? "SELECT COUNT(*), COALESCE(SUM(f.fac_total), 0) FROM factura f "
                    + "WHERE f.fac_tipo = 'FACT' AND f.fac_numero > 0 AND f.fac_fecha BETWEEN ?1 AND ?2"
                    : "SELECT COUNT(*), COALESCE(SUM(f.fac_total), 0) FROM factura f "
                    + "WHERE f.fac_tipo = 'PROF' AND f.fac_fecha BETWEEN ?1 AND ?2";
            Query q = em.createNativeQuery(sql);
            q.setParameter(1, inicio);
            q.setParameter(2, fin);
            Object[] row = (Object[]) q.getSingleResult();
            em.getTransaction().commit();
            return new BigDecimal[]{BigDecimal.valueOf(entero(row[0])), decimal(row[1])};
        } catch (Exception e) {
            System.out.println("Error totales home " + e.getMessage());
            e.printStackTrace();
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
        } finally {
            em.close();
        }
    }

    public BigDecimal[] totalesRecaudo(Date inicio, Date fin) {
        EntityManager em = HelperPersistencia.getEMF();
        try {
            em.getTransaction().begin();
            Query q = em.createNativeQuery(
                    "SELECT COALESCE(SUM(f.valor_comprobante), 0), COALESCE(SUM(f.valor_efectivo), 0) "
                    + "FROM factura f "
                    + "WHERE ((f.fac_tipo = 'FACT' AND f.fac_numero > 0) OR f.fac_tipo = 'NTV') "
                    + "AND f.fac_fecha BETWEEN ?1 AND ?2");
            q.setParameter(1, inicio);
            q.setParameter(2, fin);
            Object[] row = (Object[]) q.getSingleResult();
            em.getTransaction().commit();
            return new BigDecimal[]{decimal(row[0]), decimal(row[1])};
        } catch (Exception e) {
            System.out.println("Error recaudo home " + e.getMessage());
            e.printStackTrace();
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
        } finally {
            em.close();
        }
    }

    private ModeloEstadisticaPeriodo obtener(Map<String, ModeloEstadisticaPeriodo> mapa, String periodo) {
        ModeloEstadisticaPeriodo m = mapa.get(periodo);
        if (m == null) {
            m = new ModeloEstadisticaPeriodo();
            m.setPeriodo(periodo);
            mapa.put(periodo, m);
        }
        return m;
    }
}
