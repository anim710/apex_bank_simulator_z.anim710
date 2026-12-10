package com.bank.controller;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.NodeList;

import com.bank.service.Services;

/**
 * Catches the most common JavaFX mistake without opening a window: a typo between an .fxml file and its
 * controller. Every fx:id must be a field of the controller, and every "#handler" must be one of its methods.
 */
class FxmlFilesTest {

    private static final String FX_NAMESPACE = "http://javafx.com/fxml";

    @ParameterizedTest
    @ValueSource(strings = {Navigator.LOGIN, Navigator.REGISTER, Navigator.DASHBOARD, Navigator.TRANSACTION,
            Navigator.STATEMENT, Navigator.LOANS, Navigator.ADMIN, "sidebar.fxml"})
    void everyIdAndHandlerExistsInTheController(String screen) throws Exception {
        Element root = parse(screen);
        String controllerName = root.getAttributeNS(FX_NAMESPACE, "controller");
        assertFalse(controllerName.isEmpty(), screen + " has no fx:controller");
        Class<?> controller = Class.forName(controllerName);
        assertDoesNotThrow(() -> controller.getConstructor(Services.class),
                controllerName + " needs a public constructor that takes Services");

        NodeList elements = root.getElementsByTagName("*");
        checkElement(screen, controller, root);
        for (int i = 0; i < elements.getLength(); i++) {
            checkElement(screen, controller, (Element) elements.item(i));
        }
    }

    private static void checkElement(String screen, Class<?> controller, Element element) {
        String id = element.getAttributeNS(FX_NAMESPACE, "id");
        if (!id.isEmpty()) {
            assertDoesNotThrow(() -> controller.getDeclaredField(id),
                    screen + ": fx:id=\"" + id + "\" has no field in " + controller.getSimpleName());
        }
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            String name = attributes.item(i).getNodeName();
            String value = attributes.item(i).getNodeValue();
            if (name.startsWith("on") && value.startsWith("#")) {
                String handler = value.substring(1);
                assertDoesNotThrow(() -> controller.getDeclaredMethod(handler),
                        screen + ": handler " + value + " has no method in " + controller.getSimpleName());
            }
        }
    }

    private static Element parse(String screen) throws Exception {
        try (InputStream in = FxmlFilesTest.class.getResourceAsStream("/fxml/" + screen)) {
            assertNotNull(in, "Missing file /fxml/" + screen);
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            return factory.newDocumentBuilder().parse(in).getDocumentElement();
        }
    }
}
