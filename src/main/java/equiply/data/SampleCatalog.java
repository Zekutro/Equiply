package equiply.data;

import equiply.model.Equipment;

import java.util.ArrayList;
import java.util.List;

/**
 * Realistic sample equipment for a campus equipment room, covering the
 * eight categories used by Equiply. DataStore installs these only when
 * necessary (see DataStore.installSampleCatalogIfNeeded): an item is
 * skipped when its ID or name already exists, so nothing is duplicated.
 * schema.sql contains the same rows (INSERT IGNORE) for MySQL setups.
 *
 * EQ001-EQ003 are the original three seed records.
 */
public final class SampleCatalog {

    public static final String COMPUTERS = "Computers & Laptops";
    public static final String CAMERAS = "Cameras & Photography";
    public static final String AUDIO = "Microphones & Audio";
    public static final String PROJECTORS = "Projectors & Presentation";
    public static final String SPEAKERS = "Speakers & Sound Systems";
    public static final String LIGHTING = "Tripods & Lighting";
    public static final String LABORATORY = "Laboratory Equipment";
    public static final String CABLES = "Cables & Accessories";

    public static final String[] CATEGORIES = {
            COMPUTERS, CAMERAS, AUDIO, PROJECTORS, SPEAKERS, LIGHTING, LABORATORY, CABLES
    };

    private SampleCatalog() {
    }

    // The three original seed records only (used by the automated tests).
    public static List<Equipment> minimal() {
        List<Equipment> list = new ArrayList<>();
        list.add(item("EQ001", "Projector", PROJECTORS, 3, "Multimedia Laboratory", "Good",
                "Epson EB-X49 XGA projector, 3600 lumens, HDMI/VGA input, with carrying case."));
        list.add(item("EQ002", "PC - 12", COMPUTERS, 1, "Computer Lab 2", "Fair",
                "Desktop PC, Core i5, 8 GB RAM, 256 GB SSD, with monitor, keyboard and mouse."));
        list.add(item("EQ003", "Sound System", SPEAKERS, 2, "AV Room", "Good",
                "Portable PA sound system, 2 x 12-inch speakers, 4-channel mixer, wireless receiver."));
        return list;
    }

    // The full catalog (minimal() plus 21 more items).
    public static List<Equipment> full() {
        List<Equipment> list = minimal();
        list.add(item("EQ004", "Laptop - Dell Latitude 3420", COMPUTERS, 10, "IT Equipment Room", "Good",
                "14-inch laptop, Core i5, 16 GB RAM, 512 GB SSD, Windows 11, charger included."));
        list.add(item("EQ005", "Laptop - Lenovo ThinkPad E14", COMPUTERS, 6, "IT Equipment Room", "Fair",
                "14-inch laptop, Ryzen 5, 8 GB RAM, 256 GB SSD, charger included."));
        list.add(item("EQ006", "Tablet - iPad 9th Gen", COMPUTERS, 4, "IT Equipment Room", "Good",
                "10.2-inch tablet, 64 GB, with Apple Pencil and protective case."));
        list.add(item("EQ007", "DSLR Camera - Canon EOS 90D", CAMERAS, 3, "Media Room", "Good",
                "32.5 MP DSLR with 18-135 mm lens, two batteries, charger and 64 GB SD card."));
        list.add(item("EQ008", "Mirrorless Camera - Sony A6400", CAMERAS, 2, "Media Room", "Good",
                "24.2 MP mirrorless camera with 16-50 mm kit lens, 2 batteries and SD card."));
        list.add(item("EQ009", "Action Camera - GoPro Hero 11", CAMERAS, 2, "Media Room", "Fair",
                "5.3K action camera with waterproof housing, mounts and a spare battery."));
        list.add(item("EQ010", "Wireless Handheld Microphone - Shure SM58", AUDIO, 6, "AV Room", "Good",
                "Handheld wireless microphone set with receiver and 2 AA batteries per unit."));
        list.add(item("EQ011", "Lavalier Microphone Kit - Rode Wireless GO", AUDIO, 3, "Media Room", "Good",
                "Clip-on wireless lavalier set (transmitter + receiver), USB-C charging."));
        list.add(item("EQ012", "Audio Interface - Focusrite Scarlett 2i2", AUDIO, 2, "Media Room", "Good",
                "2-in/2-out USB audio interface for recording, with USB cable."));
        list.add(item("EQ013", "Projector - BenQ MS550", PROJECTORS, 4, "Multimedia Laboratory", "Good",
                "SVGA projector, 3600 lumens, HDMI/VGA, remote control and power cable."));
        list.add(item("EQ014", "Projector Screen - 100 inch", PROJECTORS, 3, "Multimedia Laboratory", "Good",
                "Tripod-stand projection screen, 100-inch diagonal, 4:3."));
        list.add(item("EQ015", "Wireless Presenter - Logitech R400", PROJECTORS, 8, "Multimedia Laboratory", "Fair",
                "Wireless slide clicker with laser pointer and USB receiver."));
        list.add(item("EQ016", "Bluetooth Speaker - JBL PartyBox 110", SPEAKERS, 3, "AV Room", "Good",
                "160 W portable party speaker, Bluetooth/USB/AUX, rechargeable battery."));
        list.add(item("EQ017", "Powered Speaker - Yamaha HS8", SPEAKERS, 2, "Media Room", "Good",
                "8-inch powered studio monitor speaker (sold per piece), XLR/TRS input."));
        list.add(item("EQ018", "Camera Tripod - Manfrotto Compact", LIGHTING, 6, "Media Room", "Good",
                "Aluminium tripod, 3-way head, quick-release plate, carry bag."));
        list.add(item("EQ019", "LED Panel Light - Godox LED64", LIGHTING, 5, "Media Room", "Good",
                "On-camera LED video light with dimmer, battery and charger."));
        list.add(item("EQ020", "Softbox Lighting Kit", LIGHTING, 2, "Media Room", "Fair",
                "2 x 50x70 cm softboxes with stands and daylight bulbs."));
        list.add(item("EQ021", "Digital Microscope - Olympus CX23", LABORATORY, 8, "Science Laboratory", "Good",
                "Binocular compound microscope, 4x/10x/40x objectives, LED illumination."));
        list.add(item("EQ022", "Digital Multimeter - Fluke 117", LABORATORY, 10, "Electronics Laboratory", "Good",
                "True-RMS digital multimeter with test leads and carrying pouch."));
        list.add(item("EQ023", "HDMI Cable 10 m", CABLES, 12, "IT Equipment Room", "Good",
                "10-metre High-Speed HDMI cable, 4K capable."));
        list.add(item("EQ024", "USB-C Multiport Adapter", CABLES, 10, "IT Equipment Room", "Good",
                "USB-C hub: HDMI, VGA, 2 x USB-A, SD card reader, 100 W pass-through charging."));
        return list;
    }

    private static Equipment item(String id, String name, String category, int qty, String location,
                                   String condition, String description) {
        return new Equipment(id, name, category, qty, location, condition, "Available", description);
    }
}
