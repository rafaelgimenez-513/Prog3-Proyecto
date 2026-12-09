package main;


import java.util.List;

import javax.swing.SwingUtilities;

import db.GestorBD;
import domain.Juego;
import domain.Usuario;
import gui.VentanaPrincipal;

public class Main {

    public static void main(String[] args) {
    	SwingUtilities.invokeLater(() -> {
            GestorBD gestorBD = new GestorBD();
            gestorBD.crearTablas();
            gestorBD.inicializarDatosPorDefecto();

            List<Usuario> listaUsuarios = gestorBD.obtenerTodosLosUsuarios();
            List<Juego> listaJuegos = gestorBD.obtenerTodosLosJuegos(listaUsuarios);
            gestorBD.cargarBibliotecasUsuarios(listaUsuarios, listaJuegos);

            VentanaPrincipal.abrirLogin(listaUsuarios, listaJuegos, gestorBD);
    	});
    }
        
}
