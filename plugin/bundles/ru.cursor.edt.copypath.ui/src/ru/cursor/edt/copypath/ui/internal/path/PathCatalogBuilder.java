package ru.cursor.edt.copypath.ui.internal.path;

import com._1c.g5.v8.dt.bsl.model.Module;
import com._1c.g5.v8.dt.metadata.mdclass.CommonForm;
import com._1c.g5.v8.dt.metadata.mdclass.CommonModule;
import org.eclipse.emf.ecore.EObject;

import ru.cursor.edt.copypath.ui.internal.Messages;
import ru.cursor.edt.copypath.ui.internal.path.MenuEntry.MenuGroup;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Строит пункты меню на основе фактического списка файлов объекта метаданных.
 */
public final class PathCatalogBuilder
{
    private final List<MenuEntry> entries = new ArrayList<>();
    private final Set<Path> addedPaths = new HashSet<>();

    /**
     * Быстрая проверка для {@code PropertyTester} без полного сканирования дерева файлов.
     */
    public static boolean hasEntries(MetadataSelectionResolver.ResolvedSelection selection)
    {
        if (selection == null)
        {
            return false;
        }
        return switch (selection.getKind())
        {
            case METADATA_COLLECTION_FOLDER -> NavigatorAdapterSupport.isMetadataCollectionFolderAdapter(selection.getSource())
                && NavigatorAdapterSupport.collectionFolderPath(selection.getSource()) != null;
            case METADATA_ROOT -> {
                yield ObjectFileIndex.locateOwnerObjectFolder(selection.getEObject()) != null;
            }
            case FORM -> subElementFolder(selection.getEObject(), MetadataCollectionDirs.FORMS) != null;
            case COMMAND -> subElementFolder(selection.getEObject(), MetadataCollectionDirs.COMMANDS) != null;
            case TEMPLATE -> subElementFolder(selection.getEObject(), MetadataCollectionDirs.TEMPLATES) != null;
            case MODULE -> {
                String path = PathResolver.moduleAbsolutePath((Module)selection.getEObject());
                yield path != null && !path.isBlank() && Files.isRegularFile(Path.of(path));
            }
            default -> false;
        };
    }

    public List<MenuEntry> build(MetadataSelectionResolver.ResolvedSelection selection)
    {
        entries.clear();
        addedPaths.clear();
        if (selection == null)
        {
            return List.of();
        }
        switch (selection.getKind())
        {
            case METADATA_ROOT:
                buildMetadataRoot(selection.getEObject());
                break;
            case METADATA_COLLECTION_FOLDER:
                buildMetadataCollectionFolder(selection);
                break;
            case FORM:
                buildForm(selection.getEObject());
                break;
            case COMMAND:
                buildCommand(selection.getEObject());
                break;
            case TEMPLATE:
                buildTemplate(selection.getEObject());
                break;
            case MODULE:
                buildModule((Module)selection.getEObject());
                break;
            default:
                break;
        }
        return List.copyOf(entries);
    }

    private static String subElementFolder(EObject subElement, String subDirName)
    {
        EObject owner = ObjectFileIndex.findOwnerMetadataObject(subElement);
        String name = ObjectFileIndex.metadataName(subElement);
        if (name == null || name.isBlank())
        {
            return null;
        }
        if (owner != null)
        {
            String folder = ObjectFileIndex.findSubElementFolderPath(
                ObjectFileIndex.locateOwnerObjectFolder(owner), subDirName, name);
            if (folder != null)
            {
                return folder;
            }
        }
        // An indexed child can be detached from its owner in a lazy-loaded model.
        String fromStorage = EmfStorageRelativePath.elementFolderAbsolute(subElement, subDirName);
        if (fromStorage != null)
        {
            Path folder = Path.of(fromStorage);
            if (Files.isDirectory(folder) && name.equalsIgnoreCase(folder.getFileName().toString()))
            {
                return folder.toString();
            }
        }
        return null;
    }

    private void buildMetadataCollectionFolder(MetadataSelectionResolver.ResolvedSelection selection)
    {
        if (NavigatorAdapterSupport.isMetadataCollectionFolderAdapter(selection.getSource()))
        {
            addPath(Messages.Entry_objectFolder,
                NavigatorAdapterSupport.collectionFolderPath(selection.getSource()),
                MenuGroup.FOLDER_AND_MODULES);
        }
    }

    private void buildMetadataRoot(EObject root)
    {
        ObjectFileIndex index = ObjectFileIndex.scan(ObjectFileIndex.locateOwnerObjectFolder(root));
        if (index.isEmpty())
        {
            return;
        }
        addPath(Messages.Entry_objectFolder, index.getObjectFolder(), MenuGroup.FOLDER_AND_MODULES);
        for (Map.Entry<String, String> module : index.getRootModules().entrySet())
        {
            addPath(resolveRootModuleLabel(root, module.getKey()), module.getValue(), MenuGroup.FOLDER_AND_MODULES);
        }
        addMetadataFile(index.getMetadataFile());
        for (String file : index.getOtherRootFiles())
        {
            addPath(Path.of(file).getFileName().toString(), file, MenuGroup.METADATA);
        }
        for (Map.Entry<String, String> form : index.getFormFolders().entrySet())
        {
            addPath(Messages.form(form.getKey()), form.getValue(), MenuGroup.FORMS);
        }
        for (Map.Entry<String, String> command : index.getCommandFolders().entrySet())
        {
            addPath(Messages.command(command.getKey()), command.getValue(), MenuGroup.COMMANDS);
        }
        for (Map.Entry<String, String> template : index.getTemplateFolders().entrySet())
        {
            addPath(Messages.template(template.getKey()), template.getValue(), MenuGroup.TEMPLATES);
        }
        if (index.hasMoreThanMetadataFile())
        {
            entries.add(MenuEntry.action(Messages.Entry_allObjectFiles, index::getAllFiles, MenuGroup.ALL_FILES));
        }
    }

    private void buildForm(EObject formObject)
    {
        String folder = subElementFolder(formObject, MetadataCollectionDirs.FORMS);
        addPath(Messages.Entry_formFolder, folder, MenuGroup.FOLDER_AND_MODULES);
        addPath(Messages.Entry_formModule, ObjectFileIndex.findFileInFolder(folder, "Module.bsl"),
            MenuGroup.FOLDER_AND_MODULES);
        String metadata = ObjectFileIndex.findFileInFolder(folder, "Form.form");
        addMetadataFile(metadata != null ? metadata : ObjectFileIndex.findFileEndingWith(folder, ".form"));
    }

    private void buildCommand(EObject commandObject)
    {
        String folder = subElementFolder(commandObject, MetadataCollectionDirs.COMMANDS);
        addPath(Messages.Entry_commandFolder, folder, MenuGroup.FOLDER_AND_MODULES);
        addPath(Messages.Entry_commandModule, ObjectFileIndex.findFileInFolder(folder, "CommandModule.bsl"),
            MenuGroup.FOLDER_AND_MODULES);
    }

    private void buildTemplate(EObject templateObject)
    {
        String folder = subElementFolder(templateObject, MetadataCollectionDirs.TEMPLATES);
        addPath(Messages.Entry_templateFolder, folder, MenuGroup.FOLDER_AND_MODULES);
        for (String file : ObjectFileIndex.directFiles(folder))
        {
            addPath(Path.of(file).getFileName().toString(), file, MenuGroup.METADATA);
        }
    }

    private void addMetadataFile(String file)
    {
        if (file != null)
        {
            addPath(Messages.metadataFile(extensionOf(file)), file, MenuGroup.METADATA);
        }
    }

    private void buildModule(Module module)
    {
        String path = PathResolver.moduleAbsolutePath(module);
        addPath(resolveModuleLabel(module, path), path, MenuGroup.FOLDER_AND_MODULES);
    }

    private String resolveRootModuleLabel(EObject root, String fileName)
    {
        String stem = Path.of(fileName).getFileName().toString();
        int dot = stem.lastIndexOf('.');
        if (dot > 0)
        {
            stem = stem.substring(0, dot);
        }
        return switch (stem)
        {
            case "ObjectModule" -> Messages.Entry_objectModule; //$NON-NLS-1$
            case "ManagerModule" -> Messages.Entry_managerModule; //$NON-NLS-1$
            case "RecordSetModule" -> Messages.Entry_recordSetModule; //$NON-NLS-1$
            case "ValueManagerModule" -> fileName;
            case "CommandModule" -> Messages.Entry_commandModule;
            case "Module" -> root instanceof CommonForm
                ? Messages.Entry_formModule
                : root instanceof CommonModule
                    ? Messages.Entry_commonModule : fileName; //$NON-NLS-1$
            default -> fileName;
        };
    }

    private String resolveModuleLabel(Module module, String path)
    {
        String kind = PathResolver.moduleLabelFromPath(path);
        if (kind == null)
        {
            return Messages.Entry_module;
        }
        return switch (kind)
        {
            case "object" -> Messages.Entry_objectModule; //$NON-NLS-1$
            case "manager" -> Messages.Entry_managerModule; //$NON-NLS-1$
            case "recordSet" -> Messages.Entry_recordSetModule; //$NON-NLS-1$
            case "command" -> Messages.Entry_commandModule; //$NON-NLS-1$
            case "form" -> module.eContainer() instanceof CommonModule
                ? Messages.Entry_commonModule : Messages.Entry_formModule; //$NON-NLS-1$
            default -> Messages.Entry_module;
        };
    }

    private String extensionOf(String path)
    {
        int dot = path.lastIndexOf('.');
        return dot >= 0 ? path.substring(dot + 1) : ""; //$NON-NLS-1$
    }

    private void addPath(String label, String path, MenuGroup group)
    {
        if (path == null || path.isBlank())
        {
            return;
        }
        Path candidate = Path.of(path).toAbsolutePath().normalize();
        if (Files.exists(candidate) && addedPaths.add(candidate))
        {
            entries.add(MenuEntry.action(label, candidate.toString(), group));
        }
    }
}
