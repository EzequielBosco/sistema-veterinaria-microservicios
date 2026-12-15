package com.veterinaria.duenio.domain.model;

import com.veterinaria.duenio.domain.exception.BadRequestException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Entidad raiz del bounded context Duenio.
 * Los campos de la antigua clase abstracta Persona (nombre, apellido, telefono, email)
 * quedan aplanados aca: los microservicios no comparten clases de dominio.
 * La lista de mascotas ya no vive aca: ms-mascota guarda el duenioId.
 */
@Entity
@Table(name = "duenios")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Duenio {

    // static: no son columnas, JPA no persiste los campos estaticos
    private static final String CARACTERES_DE_FORMATO = "[\\s()-]";   // espacios, parentesis y guiones
    private static final String TELEFONO_VALIDO = "\\d{10,13}";       // solo digitos, de 10 a 13
    private static final String MENSAJE_TELEFONO_INVALIDO = "El teléfono debe tener entre 10 y 13 dígitos numéricos.";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_duenio")
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 100)
    private String apellido;

    @Column(nullable = false, length = 30)
    private String telefono;

    @Column(length = 150, unique = true)
    private String email;

    @Column(nullable = false, unique = true, length = 30)
    private String cedula;

    /**
     * Regla de dominio: el telefono tiene que servir para contactar al duenio.
     * Descarta el formato que haya escrito el usuario (espacios, guiones y parentesis) y exige que lo que
     * queda sean solo digitos, entre 10 y 13. Si es valido, el duenio queda con el telefono limpio;
     * si es nulo, vacio o invalido, lanza BadRequestException (400) y el telefono no se modifica.
     * La invoca el caso de uso (DuenioServiceImpl) antes de guardar.
     */
    public void validarTelefono() {
        String limpio = telefono == null ? "" : telefono.replaceAll(CARACTERES_DE_FORMATO, "");
        if (!limpio.matches(TELEFONO_VALIDO)) {
            throw new BadRequestException(MENSAJE_TELEFONO_INVALIDO);
        }
        telefono = limpio;
    }
}
