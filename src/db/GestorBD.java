
package db;

import java.awt.Image;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JOptionPane;
import domain.Categoria;
import domain.Juego;
import domain.TipoUsuario;
import domain.Usuario;

public class GestorBD {

    private static final String RUTA_CARPETA_DB = "resources/db";
    private static final String URL_DB = "jdbc:sqlite:" + RUTA_CARPETA_DB + "/steam.db";

    public GestorBD() {
        File carpeta = new File(RUTA_CARPETA_DB);
        if (!carpeta.exists()) {
            carpeta.mkdirs();
        }
    }

    private Connection conectar() throws SQLException {
        Connection conn = DriverManager.getConnection(URL_DB);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
        }
        return conn;
    }

    public void crearTablas() {
        String sqlUsuarios = "CREATE TABLE IF NOT EXISTS usuarios ("
                + "nombre TEXT PRIMARY KEY, "
                + "contrasena TEXT NOT NULL, "
                + "tipo_usuario TEXT NOT NULL, "
                + "biografia TEXT, "
                + "estado_conexion TEXT, "
                + "ruta_avatar TEXT"
                + ");";

        String sqlJuegos = "CREATE TABLE IF NOT EXISTS juegos ("
                + "nombre TEXT PRIMARY KEY, "
                + "peso REAL NOT NULL, "
                + "categoria TEXT NOT NULL, "
                + "desarrollador TEXT NOT NULL, "
                + "jugadores_simultaneos INTEGER DEFAULT 0, "
                + "ventas INTEGER DEFAULT 0, "
                + "ruta_icono TEXT, "
                + "disponible INTEGER NOT NULL DEFAULT 1, "
                + "FOREIGN KEY (desarrollador) REFERENCES usuarios(nombre) ON DELETE CASCADE"
                + ");";

        String sqlBiblioteca = "CREATE TABLE IF NOT EXISTS biblioteca ("
                + "nombre_usuario TEXT NOT NULL, "
                + "nombre_juego TEXT NOT NULL, "
                + "PRIMARY KEY (nombre_usuario, nombre_juego), "
                + "FOREIGN KEY (nombre_usuario) REFERENCES usuarios(nombre) ON DELETE CASCADE, "
                + "FOREIGN KEY (nombre_juego) REFERENCES juegos(nombre) ON DELETE CASCADE"
                + ");";

        try (Connection conn = conectar();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sqlUsuarios);
            stmt.execute(sqlJuegos);
            stmt.execute(sqlBiblioteca);

            // Añadimos la columna tambien si la base de datos ya existia
            boolean existeDisponible = false;

            try (ResultSet rs = stmt.executeQuery("PRAGMA table_info(juegos)")) {
                while (rs.next()) {
                    if ("disponible".equals(rs.getString("name"))) {
                        existeDisponible = true;
                    }
                }
            }

            if (!existeDisponible) {
                stmt.execute("ALTER TABLE juegos ADD COLUMN disponible INTEGER NOT NULL DEFAULT 1");
            }

        } catch (SQLException e) {
            mostrarError("Error al crear las tablas en la base de datos SQLite", e);
        }
    }

    public boolean insertarUsuario(Usuario u, String rutaAvatar) {
        String sql = "INSERT OR IGNORE INTO usuarios "
                + "(nombre, contrasena, tipo_usuario, biografia, estado_conexion, ruta_avatar) "
                + "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, u.getNombre());
            pstmt.setString(2, u.getContraseña());
            pstmt.setString(3, u.getTipoUsuario().name());
            pstmt.setString(4, u.getBiografia());
            pstmt.setString(5, u.getEstadoConexion());
            pstmt.setString(6, rutaAvatar);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            mostrarError("Error al insertar el usuario '" + u.getNombre() + "'", e);
            return false;
        }
    }

    public boolean insertarJuego(Juego j, String rutaIcono) {
        String sql = "INSERT OR IGNORE INTO juegos "
                + "(nombre, peso, categoria, desarrollador, jugadores_simultaneos, ventas, ruta_icono) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, j.getNombre());
            pstmt.setDouble(2, j.getPeso());
            pstmt.setString(3, j.getCategoria().name());
            pstmt.setString(4, j.getDesarrollador().getNombre());
            pstmt.setInt(5, j.getJugadoresSimultaneos());
            pstmt.setInt(6, j.getVentas());
            pstmt.setString(7, rutaIcono);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            mostrarError("Error al insertar el juego '" + j.getNombre() + "'", e);
            return false;
        }
    }

    public boolean agregarJuegoABiblioteca(String nombreUsuario, String nombreJuego) {
        String sql = "INSERT OR IGNORE INTO biblioteca (nombre_usuario, nombre_juego) VALUES (?, ?)";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, nombreUsuario);
            pstmt.setString(2, nombreJuego);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            mostrarError("Error al añadir '" + nombreJuego + "' a la biblioteca de '" + nombreUsuario + "'", e);
            return false;
        }
    }

    public List<Usuario> obtenerTodosLosUsuarios() {
        List<Usuario> usuarios = new ArrayList<>();
        String sql = "SELECT nombre, contrasena, tipo_usuario, biografia, estado_conexion, ruta_avatar FROM usuarios";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                String nombre = rs.getString("nombre");
                String pass = rs.getString("contrasena");
                TipoUsuario tipo = TipoUsuario.valueOf(rs.getString("tipo_usuario"));

                Usuario u = new Usuario(nombre, pass, tipo);
                u.setBiografia(rs.getString("biografia"));
                u.setEstadoConexion(rs.getString("estado_conexion"));

                String rutaAvatar = rs.getString("ruta_avatar");
                if (rutaAvatar != null && !rutaAvatar.isEmpty()) {
                    u.setAvatar(cargarIconoEscalado(rutaAvatar, 76, 76));
                }

                usuarios.add(u);
            }
        } catch (SQLException e) {
            mostrarError("Error al consultar la lista de usuarios desde SQLite", e);
        }
        return usuarios;
    }

    public List<Juego> obtenerTodosLosJuegos(List<Usuario> usuariosExistentes) {
        List<Juego> juegos = new ArrayList<>();
        Map<String, Usuario> mapaUsuarios = new HashMap<>();

        for (Usuario u : usuariosExistentes) {
            mapaUsuarios.put(u.getNombre(), u);
        }

        String sql = "SELECT nombre, peso, categoria, desarrollador, jugadores_simultaneos, ventas, ruta_icono, disponible FROM juegos";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                String nombre = rs.getString("nombre");
                double peso = rs.getDouble("peso");
                Categoria cat = Categoria.valueOf(rs.getString("categoria"));
                String nombreDev = rs.getString("desarrollador");
                int jugadores = rs.getInt("jugadores_simultaneos");
                int ventas = rs.getInt("ventas");
                String rutaIcono = rs.getString("ruta_icono");

                Usuario dev = mapaUsuarios.get(nombreDev);
                Icon icono = (rutaIcono != null && !rutaIcono.isEmpty())
                        ? cargarIconoEscalado(rutaIcono, 40, 40)
                        : null;

                Juego juego = new Juego(icono, nombre, peso, cat, dev, jugadores, ventas);
                juego.setDisponible(rs.getInt("disponible") == 1);

                juegos.add(juego);
            }
        } catch (SQLException e) {
            mostrarError("Error al consultar el catálogo de juegos desde SQLite", e);
        }
        return juegos;
    }

    public void cargarBibliotecasUsuarios(List<Usuario> usuarios, List<Juego> juegos) {
        Map<String, Usuario> mapaUsuarios = new HashMap<>();
        for (Usuario u : usuarios) {
            mapaUsuarios.put(u.getNombre(), u);
        }

        Map<String, Juego> mapaJuegos = new HashMap<>();
        for (Juego j : juegos) {
            mapaJuegos.put(j.getNombre(), j);
        }

        String sql = "SELECT nombre_usuario, nombre_juego FROM biblioteca";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                Usuario u = mapaUsuarios.get(rs.getString("nombre_usuario"));
                Juego j = mapaJuegos.get(rs.getString("nombre_juego"));

                if (u != null && j != null) {
                    u.agregarJuegoBiblioteca(j);
                }
            }
        } catch (SQLException e) {
            mostrarError("Error al cargar las bibliotecas de los usuarios", e);
        }
    }

    public boolean actualizarPerfilUsuario(Usuario u, String nuevaRutaAvatar) {
        String sql = (nuevaRutaAvatar != null)
                ? "UPDATE usuarios SET contrasena = ?, biografia = ?, estado_conexion = ?, ruta_avatar = ? WHERE nombre = ?"
                : "UPDATE usuarios SET contrasena = ?, biografia = ?, estado_conexion = ? WHERE nombre = ?";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, u.getContraseña());
            pstmt.setString(2, u.getBiografia());
            pstmt.setString(3, u.getEstadoConexion());

            if (nuevaRutaAvatar != null) {
                pstmt.setString(4, nuevaRutaAvatar);
                pstmt.setString(5, u.getNombre());
            } else {
                pstmt.setString(4, u.getNombre());
            }

            return pstmt.executeUpdate() > 0;

        } catch (SQLException e) {
            mostrarError("Error al actualizar el perfil del usuario '" + u.getNombre() + "'", e);
            return false;
        }
    }

    public boolean actualizarEstadisticasJuego(Juego j) {
        String sql = "UPDATE juegos SET ventas = ?, jugadores_simultaneos = ? WHERE nombre = ?";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, j.getVentas());
            pstmt.setInt(2, j.getJugadoresSimultaneos());
            pstmt.setString(3, j.getNombre());
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            mostrarError("Error al actualizar estadísticas del juego '" + j.getNombre() + "'", e);
            return false;
        }
    }

    public boolean eliminarJuego(String nombreJuego) {
        String sql = "UPDATE juegos SET disponible = 0 WHERE nombre = ? AND disponible = 1";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, nombreJuego);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            mostrarError("Error al eliminar el juego '" + nombreJuego + "' de la base de datos", e);
            return false;
        }
    }

    public boolean eliminarJuegoDeBiblioteca(String nombreUsuario, String nombreJuego) {
        String sql = "DELETE FROM biblioteca WHERE nombre_usuario = ? AND nombre_juego = ?";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, nombreUsuario);
            pstmt.setString(2, nombreJuego);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            mostrarError("Error al desinstalar '" + nombreJuego + "' de la biblioteca de '" + nombreUsuario + "'", e);
            return false;
        }
    }

    public boolean hayUsuariosRegistrados() {
        String sql = "SELECT COUNT(*) FROM usuarios";

        try (Connection conn = conectar();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            return rs.next() && rs.getInt(1) > 0;
        } catch (SQLException e) {
            mostrarError("Error al comprobar si existen usuarios iniciales", e);
            return false;
        }
    }

    public void inicializarDatosPorDefecto() {
        if (hayUsuariosRegistrados()) {
            return;
        }

        Usuario cliente = new Usuario("cliente", "1234", TipoUsuario.CLIENTE);
        Usuario dev1 = new Usuario("Valve", "1234", TipoUsuario.DESARROLLADOR);
        Usuario dev2 = new Usuario("Scott", "1234", TipoUsuario.DESARROLLADOR);
        Usuario admin = new Usuario("admin", "1234", TipoUsuario.ADMINISTRADOR);

        insertarUsuario(cliente, null);
        insertarUsuario(dev1, null);
        insertarUsuario(dev2, null);
        insertarUsuario(admin, null);

        insertarJuego(new Juego(null, "Minecraft", 520.0, Categoria.JUEGO, dev1, 340, 1500), "resources/images/minecraft.png");
        insertarJuego(new Juego(null, "Counter-Strike", 850.0, Categoria.JUEGO, dev1, 510, 1280), "resources/images/counter-strike.png");
        insertarJuego(new Juego(null, "Dragon Quest", 640.0, Categoria.JUEGO, dev1, 95, 430), "resources/images/dragon-quest.png");
        insertarJuego(new Juego(null, "Discord", 140.0, Categoria.REDES, dev1, 890, 2100), "resources/images/discord.png");
        insertarJuego(new Juego(null, "Subnautica", 710.0, Categoria.JUEGO, dev1, 130, 620), "resources/images/subnautica.png");
        insertarJuego(new Juego(null, "YouTube", 95.0, Categoria.REDES, dev1, 1200, 3400), "resources/images/youtube.png");
        insertarJuego(new Juego(null, "Fortnite", 920.0, Categoria.JUEGO, dev1, 780, 1950), "resources/images/fortnite.png");
        insertarJuego(new Juego(null, "Five Nights at Freddy's 2", 260.0, Categoria.JUEGO, dev2, 85, 740), "resources/images/fnaf2.png");
        insertarJuego(new Juego(null, "Five Nights at Freddy's 3", 290.0, Categoria.JUEGO, dev2, 70, 680), "resources/images/fnaf3.png");
        insertarJuego(new Juego(null, "Five Nights at Freddy's 4", 330.0, Categoria.JUEGO, dev2, 110, 810), "resources/images/fnaf4.png");
    }

    private Icon cargarIconoEscalado(String ruta, int ancho, int alto) {
        ImageIcon icono = new ImageIcon(ruta);

        if (icono.getIconWidth() <= 0) {
            return null;
        }

        Image escalada = icono.getImage().getScaledInstance(ancho, alto, Image.SCALE_SMOOTH);
        return new ImageIcon(escalada);
    }

    private void mostrarError(String contexto, SQLException e) {
        System.err.println(contexto + ": " + e.getMessage());

        JOptionPane.showMessageDialog(
                null,
                contexto + ".\nDetalle técnico: " + e.getMessage(),
                "Error de Base de Datos (SQLite)",
                JOptionPane.ERROR_MESSAGE);
    }
}
