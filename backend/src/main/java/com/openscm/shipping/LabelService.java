package com.openscm.shipping;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.Barcode;
import com.lowagie.text.pdf.Barcode128;
import com.lowagie.text.pdf.PdfWriter;
import com.openscm.events.LabelReissued;
import com.openscm.identity.CurrentUserProvider;
import com.openscm.masterdata.MasterdataService;
import com.openscm.masterdata.Plant;
import com.openscm.masterdata.Supplier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 4x6 inch shipping labels (OpenPDF, Code128 barcode of the package no). Labels exist only for CONFIRMED shipments.
 * Every print increments {@code label_print_count} (atomic UPDATE, so the row lock decides which concurrent print is
 * first); the first print is not a reissue, every later print publishes {@link LabelReissued}.
 */
@Service
@Transactional
class LabelService {

    /** 4 x 6 inch at 72 pt per inch. */
    static final Rectangle LABEL_SIZE = new Rectangle(288, 432);

    private final ShipmentMapper mapper;
    private final ShipmentService shipments;
    private final MasterdataService masterdata;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;

    LabelService(
            ShipmentMapper mapper,
            ShipmentService shipments,
            MasterdataService masterdata,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.shipments = shipments;
        this.masterdata = masterdata;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    /** Label of one package; empty when the package does not exist or is not visible to the user. */
    Optional<byte[]> packageLabel(long packageId) {
        Optional<ShipmentPackage> pkg = mapper.findPackage(packageId);
        if (pkg.isEmpty()) {
            return Optional.empty();
        }
        Optional<Shipment> shipment = shipments.findVisible(pkg.get().shipmentId());
        return shipment.map(s -> render(s, List.of(pkg.get())));
    }

    /** Labels of every package of the shipment, one page each. */
    Optional<byte[]> shipmentLabels(long shipmentId) {
        return shipments.findVisible(shipmentId).map(s -> render(s, mapper.findPackages(s.id())));
    }

    private byte[] render(Shipment shipment, List<ShipmentPackage> selected) {
        if (shipment.status() != ShipmentStatus.CONFIRMED) {
            throw new ShipmentStateException("Labels can only be printed for CONFIRMED shipments; "
                    + shipment.shipmentNo() + " is " + shipment.status(), ShipmentStateException.SHIPMENT_STATE);
        }
        List<ShipmentPackage> all = mapper.findPackages(shipment.id());
        Map<Long, List<ShipmentPackageLine>> lines = new HashMap<>();
        for (ShipmentPackageLine l : mapper.findLinesByShipment(shipment.id())) {
            lines.computeIfAbsent(l.packageId(), k -> new ArrayList<>()).add(l);
        }
        String supplier = masterdata.findActiveSupplier(shipment.supplierCode())
                .map(Supplier::name).map(n -> shipment.supplierCode() + " " + n).orElse(shipment.supplierCode());
        String plant = masterdata.findActivePlant(shipment.shipToPlantCode())
                .map(Plant::name).map(n -> shipment.shipToPlantCode() + " " + n).orElse(shipment.shipToPlantCode());

        String actor = currentUserProvider.currentUser();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(LABEL_SIZE, 14, 14, 14, 14);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.addTitle("Shipping labels " + shipment.shipmentNo());
            document.open();
            boolean first = true;
            for (ShipmentPackage pkg : selected) {
                if (!first) {
                    document.newPage();
                }
                first = false;
                int printCount = countPrint(shipment, pkg, actor);
                int index = all.indexOf(pkg) + 1;
                writePage(document, writer, shipment, pkg, index, all, lines, supplier, plant, printCount);
            }
            document.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to render shipping label for " + shipment.shipmentNo(), e);
        }
        return out.toByteArray();
    }

    private int countPrint(Shipment shipment, ShipmentPackage pkg, String actor) {
        mapper.incrementPrintCount(pkg.id());
        int count = mapper.findPrintCount(pkg.id());
        if (count > 1) {
            eventPublisher.publishEvent(new LabelReissued(shipment.id(), shipment.shipmentNo(), pkg.id(),
                    pkg.packageNo(), count, actor, Instant.now()));
        }
        return count;
    }

    private static void writePage(Document document, PdfWriter writer, Shipment shipment, ShipmentPackage pkg,
            int index, List<ShipmentPackage> all, Map<Long, List<ShipmentPackageLine>> lines, String supplier,
            String plant, int printCount) throws DocumentException {
        Font title = new Font(Font.HELVETICA, 14, Font.BOLD);
        Font label = new Font(Font.HELVETICA, 7, Font.NORMAL);
        Font value = new Font(Font.HELVETICA, 10, Font.BOLD);
        Font small = new Font(Font.HELVETICA, 8, Font.NORMAL);

        Paragraph heading = new Paragraph("SHIPPING LABEL  " + pkg.packageType(), title);
        heading.setAlignment(Element.ALIGN_CENTER);
        document.add(heading);

        field(document, "SHIP FROM (SUPPLIER)", supplier, label, value);
        field(document, "SHIP TO (PLANT)", plant, label, value);
        field(document, "SHIPMENT NO", shipment.shipmentNo(), label, value);
        field(document, "PO NO", shipment.poNo(), label, value);
        field(document, "SHIP DATE / CARRIER", shipment.shipDate()
                + (shipment.carrier() == null ? "" : "  " + shipment.carrier())
                + (shipment.trackingNo() == null ? "" : "  #" + shipment.trackingNo()), label, value);
        field(document, "PACKAGE", pkg.packageNo() + "   (" + index + " of " + all.size() + ")", label, value);

        if (pkg.packageType() == PackageType.MASTER) {
            long children = all.stream().filter(p -> pkg.id().equals(p.parentPackageId())).count();
            field(document, "CONTENTS", children + " packages", label, value);
        } else {
            document.add(new Paragraph("CONTENTS (PO LINE / ITEM / QTY)", label));
            for (ShipmentPackageLine l : lines.getOrDefault(pkg.id(), List.of())) {
                document.add(new Paragraph(l.poLineNo() + "  " + l.itemCode() + "  " + plain(l.qty()), value));
            }
        }
        if (pkg.parentPackageId() != null) {
            all.stream().filter(p -> p.id().equals(pkg.parentPackageId())).findFirst()
                    .ifPresent(p -> {
                        try {
                            document.add(new Paragraph("ON PALLET " + p.packageNo(), small));
                        } catch (DocumentException e) {
                            throw new IllegalStateException(e);
                        }
                    });
        }

        Barcode128 barcode = new Barcode128();
        barcode.setCodeType(Barcode.CODE128);
        barcode.setCode(pkg.packageNo());
        barcode.setBarHeight(50);
        Image image = barcode.createImageWithBarcode(writer.getDirectContent(), null, null);
        image.scaleToFit(250, 80);
        image.setAlignment(Element.ALIGN_CENTER);
        image.setSpacingBefore(8);
        document.add(image);

        if (printCount > 1) {
            Paragraph reissue = new Paragraph("REISSUE #" + (printCount - 1), small);
            reissue.setAlignment(Element.ALIGN_RIGHT);
            document.add(reissue);
        }
    }

    private static void field(Document document, String name, String text, Font label, Font value)
            throws DocumentException {
        document.add(new Paragraph(name, label));
        Paragraph p = new Paragraph(text, value);
        p.setSpacingAfter(2);
        document.add(p);
    }

    private static String plain(BigDecimal qty) {
        return qty.stripTrailingZeros().toPlainString();
    }
}
