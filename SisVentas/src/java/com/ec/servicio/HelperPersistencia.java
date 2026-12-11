/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package com.ec.servicio;

import java.util.HashMap;
import java.util.Map;
import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;
import javax.persistence.Persistence;

/**
 * Un EntityManagerFactory por aplicación. Crear EMF en cada consulta
 * reparsea el persistence unit, teje entidades y abre un pool nuevo.
 *
 * @author PC
 */
public class HelperPersistencia {

    private static volatile EntityManagerFactory factory;

    public static EntityManager getEMF() {
        return getFactory().createEntityManager();
    }

    private static EntityManagerFactory getFactory() {
        if (factory == null) {
            synchronized (HelperPersistencia.class) {
                if (factory == null) {
                    Map<String, Object> props = new HashMap<String, Object>();
                    props.put("eclipselink.cache.shared.default", "false");
                    props.put("eclipselink.query-results-cache", "false");
                    factory = Persistence.createEntityManagerFactory("SisVentasPU", props);
                }
            }
        }
        return factory;
    }

    public static void close() {
        synchronized (HelperPersistencia.class) {
            if (factory != null && factory.isOpen()) {
                factory.close();
            }
            factory = null;
        }
    }
}
