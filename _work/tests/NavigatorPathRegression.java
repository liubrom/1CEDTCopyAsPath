package ru.cursor.edt.copypath.ui.internal.path;

import com._1c.g5.v8.dt.metadata.mdclass.AbstractForm;
import com._1c.g5.v8.dt.metadata.mdclass.BasicCommand;
import com._1c.g5.v8.dt.metadata.mdclass.BasicForm;
import com._1c.g5.v8.dt.metadata.mdclass.BasicTemplate;
import com._1c.g5.v8.dt.metadata.mdclass.CommonAttribute;
import com._1c.g5.v8.dt.metadata.mdclass.CommonCommand;
import com._1c.g5.v8.dt.metadata.mdclass.CommonForm;
import com._1c.g5.v8.dt.metadata.mdclass.CommonTemplate;
import com._1c.g5.v8.dt.metadata.mdclass.Configuration;
import com._1c.g5.v8.dt.metadata.mdclass.Document;
import com._1c.g5.v8.dt.metadata.mdclass.DocumentAttribute;
import com._1c.g5.v8.dt.metadata.mdclass.DocumentTabularSection;
import com._1c.g5.v8.dt.metadata.mdclass.Subsystem;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EcoreFactory;
import org.eclipse.jface.viewers.StructuredSelection;

public final class NavigatorPathRegression {
    public static void main(String[] args) throws Exception {
        Configuration configuration = node(Configuration.class, null, null, "Configuration");
        Document document = node(Document.class, configuration, "documents", "Doc");
        checkKind(node(CommonForm.class, configuration, "commonForms", "Common"), SelectionKind.METADATA_ROOT);
        checkKind(node(CommonCommand.class, configuration, "commonCommands", "Common"), SelectionKind.METADATA_ROOT);
        checkKind(node(CommonTemplate.class, configuration, "commonTemplates", "Common"), SelectionKind.METADATA_ROOT);
        checkKind(node(CommonAttribute.class, configuration, "commonAttributes", "Common"), SelectionKind.METADATA_ROOT);
        checkKind(node(BasicForm.class, document, "forms", "Form"), SelectionKind.FORM);

        Subsystem parent = node(Subsystem.class, configuration, "subsystems", "Parent");
        Subsystem child = node(Subsystem.class, parent, "subsystems", "Child");
        checkKind(child, SelectionKind.METADATA_ROOT);
        require(ObjectFileIndex.findOwnerMetadataObject(child) == parent, "nearest owner");
        require(MetadataSelectionResolver.resolveElement(new StructuredSelection(List.of(document, parent))) == null,
            "multi-selection must not use first item");
        require(MetadataSelectionResolver.resolveElement(configuration) == null, "configuration must stay unsupported");

        Path fixture = Path.of(args[0]);
        Path commonForm = Files.createDirectories(fixture.resolve("CommonForm"));
        Files.writeString(commonForm.resolve("CommonForm.mdo"), "");
        Files.writeString(commonForm.resolve("Form.form"), "");
        Files.writeString(commonForm.resolve("Module.bsl"), "");
        Path template = Files.createDirectories(commonForm.resolve("Templates").resolve("Report"));
        Files.writeString(template.resolve("Template.mxlx"), "");

        ObjectFileIndex index = ObjectFileIndex.scan(commonForm.toString());
        require(!index.isEmpty(), "metadata root recognized");
        require(index.getRootModules().containsKey("Module.bsl"), "module discovered");
        require(index.getOtherRootFiles().contains(commonForm.resolve("Form.form").toString()), "form file discovered");
        require(index.getTemplateFolders().containsKey("Report"), "template folder discovered");
        require(ObjectFileIndex.directFiles(template.toString()).size() == 1, "template file discovered");
        require(MetadataObjectFolderLocator.isObjectRootFolder(commonForm.toString(), "CommonForm"), "own file");
        require(!MetadataObjectFolderLocator.isObjectRootFolder(commonForm.toString(), "Child"), "no parent substitution");

        MenuEntry allFiles = MenuEntry.action("all", index::getAllFiles, MenuEntry.MenuGroup.ALL_FILES);
        Path lateFile = Files.writeString(template.resolve("Late.txt"), "");
        require(allFiles.getPaths().contains(lateFile.toString()), "all-files evaluated at click time");
        System.out.println("Navigator path regression checks passed.");
    }

    private static void checkKind(EObject object, SelectionKind kind) {
        var selection = MetadataSelectionResolver.resolveElement(object);
        require(selection != null && selection.getKind() == kind, "expected " + kind);
    }

    private static <T extends EObject> T node(Class<T> type, EObject parent, String featureName, String name) {
        var feature = EcoreFactory.eINSTANCE.createEReference();
        feature.setName(featureName);
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "eContainer" -> parent;
                case "eContainingFeature" -> featureName == null ? null : feature;
                case "getName" -> name;
                case "toString" -> name;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException(method.getName());
            };
        }));
    }

    private static void require(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
