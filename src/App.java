import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.HTMLEditorKit;

public class App {
    private static final Color BACKGROUND_TOP = new Color(6, 16, 34);
    private static final Color BACKGROUND_BOTTOM = new Color(8, 28, 51);
    private static final Color CARD = new Color(12, 30, 52);
    private static final Color CARD_ALT = new Color(16, 39, 65);
    private static final Color CARD_BORDER = new Color(31, 62, 93);
    private static final Color TEXT = new Color(231, 242, 255);
    private static final Color MUTED = new Color(145, 169, 197);
    private static final Color CYAN = new Color(76, 220, 246);
    private static final Color BLUE = new Color(48, 119, 245);
    private static final Color PURPLE = new Color(111, 91, 245);

    private final JFrame window = new JFrame("XScan | Listing Inspector");
    private final JTextField listingUrl = new JTextField();
    private final JTextField manualReferencePrice = new JTextField();
    private final JTextField ollamaUrl = new JTextField("http://localhost:11434");
    private final JTextField modelName = new JTextField("qwen2.5vl:3b");
    private final JButton analyzeButton = new GlossyButton("Analyze listing", BLUE, CYAN);
    private final JButton analyzeLocalImagesButton = new GlossyButton("Analyze local photos", PURPLE, BLUE);
    private final JLabel status = new JLabel("Paste an eBay listing link to get started.");
    private final JLabel title = new JLabel("Listing details will appear here");
    private final JLabel price = new JLabel("Price: —");
    private final JLabel seller = new JLabel("Seller: —");
    private final JLabel sellerRating = new JLabel("Seller rating: —");
    private final JLabel condition = new JLabel("Listed condition: —");
    private final JLabel productRating = new JLabel("Product rating: —");
    private final JLabel valueAssessment = new JLabel("Price comparison will appear after analyzing a listing.");
    private final JTextPane visualAssessment = new JTextPane();
    private final JTextPane pagePreview = new JTextPane();

    private final ListingProvider listingProvider = new EbayListingProvider();
    private final EbayPriceComparer priceComparer = new EbayPriceComparer();
    private final OllamaClient ollamaClient = new OllamaClient();

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new App().show());
    }

    private void show() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception exception) {
            status.setText("Could not apply system appearance: " + exception.getMessage());
        }
        installTheme();

        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setMinimumSize(new Dimension(1000, 680));
        window.setSize(1240, 800);
        window.setLocationByPlatform(true);
        window.setContentPane(createContent());
        window.setVisible(true);
    }

    private JPanel createContent() {
        GradientPanel root = new GradientPanel();
        root.setLayout(new BorderLayout(18, 18));
        root.setBorder(new EmptyBorder(24, 26, 18, 26));

        JPanel top = new JPanel(new BorderLayout(0, 18));
        top.setOpaque(false);
        top.add(createHeader(), BorderLayout.NORTH);
        top.add(createInputPanel(), BorderLayout.SOUTH);

        JPanel content = new JPanel(new BorderLayout());
        content.setOpaque(false);
        JPanel details = createDetailsPanel();
        JPanel preview = createPreviewPanel();
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, details, preview);
        split.setResizeWeight(0.37);
        split.setDividerSize(12);
        split.setContinuousLayout(true);
        split.setBorder(null);
        split.setOpaque(false);
        split.setBackground(BACKGROUND_BOTTOM);
        content.add(split, BorderLayout.CENTER);

        RoundedPanel statusBar = new RoundedPanel(CARD, CARD_BORDER, 16);
        statusBar.setLayout(new BorderLayout(10, 0));
        statusBar.setBorder(new EmptyBorder(9, 14, 9, 14));
        JLabel statusDot = new JLabel("\u25cf");
        statusDot.setForeground(CYAN);
        statusDot.setFont(statusDot.getFont().deriveFont(Font.BOLD, 11f));
        status.setForeground(MUTED);
        status.setFont(status.getFont().deriveFont(Font.PLAIN, 12f));
        statusBar.add(statusDot, BorderLayout.WEST);
        statusBar.add(status, BorderLayout.CENTER);

        root.add(top, BorderLayout.NORTH);
        root.add(content, BorderLayout.CENTER);
        root.add(statusBar, BorderLayout.SOUTH);
        analyzeButton.addActionListener(this::analyzeListing);
        analyzeLocalImagesButton.addActionListener(this::analyzeLocalImages);
        listingUrl.addActionListener(this::analyzeListing);
        return root;
    }

    private JPanel createHeader() {
        JPanel header = new JPanel(new BorderLayout(20, 0));
        header.setOpaque(false);

        JPanel branding = new JPanel();
        branding.setOpaque(false);
        branding.setLayout(new javax.swing.BoxLayout(branding, javax.swing.BoxLayout.Y_AXIS));
        JLabel wordmark = new JLabel("XSCAN");
        wordmark.setFont(new Font("Segoe UI", Font.BOLD, 27));
        wordmark.setForeground(CYAN);
        JLabel tagline = new JLabel("LISTING INTELLIGENCE  /  LOCAL AI");
        tagline.setFont(new Font("Segoe UI", Font.BOLD, 11));
        tagline.setForeground(MUTED);
        tagline.setBorder(new EmptyBorder(3, 1, 0, 0));
        branding.add(wordmark);
        branding.add(tagline);

        RoundedPanel localBadge = new RoundedPanel(CARD_ALT, CARD_BORDER, 22);
        localBadge.setBorder(new EmptyBorder(9, 15, 9, 15));
        JLabel badgeText = new JLabel("●  LOCAL AI  /  OLLAMA");
        badgeText.setFont(new Font("Segoe UI", Font.BOLD, 11));
        badgeText.setForeground(new Color(135, 238, 210));
        localBadge.add(badgeText);

        header.add(branding, BorderLayout.WEST);
        header.add(localBadge, BorderLayout.EAST);
        return header;
    }

    private JPanel createInputPanel() {
        RoundedPanel inputs = new RoundedPanel(CARD, CARD_BORDER, 20);
        inputs.setLayout(new GridBagLayout());
        inputs.setBorder(new EmptyBorder(14, 16, 14, 16));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(5, 7, 5, 7);
        constraints.anchor = GridBagConstraints.CENTER;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.gridx = 0;
        constraints.gridy = 0;
        inputs.add(createFieldLabel("EBAY LISTING URL"), constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        styleField(listingUrl);
        inputs.add(listingUrl, constraints);
        constraints.gridx = 2;
        constraints.weightx = 0;
        inputs.add(analyzeButton, constraints);
        styleButton(analyzeButton);
        constraints.gridx = 3;
        inputs.add(analyzeLocalImagesButton, constraints);
        styleButton(analyzeLocalImagesButton);

        constraints.gridx = 0;
        constraints.gridy = 1;
        inputs.add(createFieldLabel("OLLAMA ADDRESS"), constraints);
        constraints.gridx = 1;
        constraints.weightx = 0.55;
        styleField(ollamaUrl);
        inputs.add(ollamaUrl, constraints);
        constraints.gridx = 2;
        constraints.weightx = 0;
        inputs.add(createFieldLabel("VISION MODEL"), constraints);
        constraints.gridx = 3;
        constraints.weightx = 0.45;
        styleField(modelName);
        inputs.add(modelName, constraints);

        constraints.gridx = 0;
        constraints.gridy = 2;
        constraints.weightx = 0;
        inputs.add(createFieldLabel("MANUAL MARKET VALUE (FALLBACK)"), constraints);
        constraints.gridx = 1;
        constraints.gridwidth = 3;
        constraints.weightx = 1;
        styleField(manualReferencePrice);
        manualReferencePrice.setToolTipText("Used only when public eBay search does not return enough comparable prices.");
        inputs.add(manualReferencePrice, constraints);
        return inputs;
    }

    private JPanel createDetailsPanel() {
        RoundedPanel panel = new RoundedPanel(CARD, CARD_BORDER, 22);
        panel.setLayout(new BorderLayout(12, 12));
        panel.setBorder(new EmptyBorder(17, 18, 17, 18));
        panel.add(createSectionHeading("LISTING OVERVIEW", "Extracted listing information"), BorderLayout.NORTH);

        JPanel fields = new JPanel();
        fields.setLayout(new javax.swing.BoxLayout(fields, javax.swing.BoxLayout.Y_AXIS));
        fields.setOpaque(false);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        title.setForeground(TEXT);
        title.setBorder(new EmptyBorder(10, 11, 12, 11));
        fields.add(title);
        styleDetail(price, CYAN);
        styleDetail(seller, TEXT);
        styleDetail(sellerRating, TEXT);
        styleDetail(condition, TEXT);
        styleDetail(productRating, TEXT);
        valueAssessment.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        valueAssessment.setForeground(CYAN);
        valueAssessment.setBorder(new EmptyBorder(10, 10, 10, 10));
        fields.add(price);
        fields.add(valueAssessment);
        fields.add(seller);
        fields.add(sellerRating);
        fields.add(condition);
        fields.add(productRating);

        JScrollPane fieldScroll = createScrollPane(fields, CARD_ALT);
        fieldScroll.setBorder(BorderFactory.createLineBorder(CARD_BORDER));

        RoundedPanel assessmentCard = new RoundedPanel(CARD_ALT, CARD_BORDER, 17);
        assessmentCard.setLayout(new BorderLayout(0, 10));
        assessmentCard.setBorder(new EmptyBorder(13, 14, 13, 14));
        assessmentCard.add(createSectionHeading("AI CONDITION ESTIMATE", "Visual clues only; not a guarantee"),
                BorderLayout.NORTH);
        visualAssessment.setEditable(false);
        visualAssessment.setBackground(CARD_ALT);
        visualAssessment.setForeground(TEXT);
        visualAssessment.setCaretColor(CYAN);
        visualAssessment.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        visualAssessment.setBorder(new EmptyBorder(8, 2, 6, 2));
        visualAssessment.setText("Visual condition assessment will appear after Ollama analyzes the listing images.");
        JScrollPane assessmentScroll = createScrollPane(visualAssessment, CARD_ALT);
        assessmentScroll.setBorder(null);
        assessmentCard.add(assessmentScroll, BorderLayout.CENTER);

        JPanel body = new JPanel(new BorderLayout(0, 13));
        body.setOpaque(false);
        body.add(fieldScroll, BorderLayout.NORTH);
        body.add(assessmentCard, BorderLayout.CENTER);
        JLabel disclaimer = new JLabel(
                "<html><div style='width:320px;color:#91a9c5'>"
                        + "ESTIMATE ONLY — Not an appraisal, financial advice, or a guarantee. "
                        + "Results may be inaccurate or incomplete. Verify the item, condition, "
                        + "price, shipping, taxes, and seller independently before buying. "
                        + "You are responsible for your purchase decision."
                        + "</div></html>");
        disclaimer.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        disclaimer.setBorder(new EmptyBorder(2, 4, 0, 4));
        body.add(disclaimer, BorderLayout.SOUTH);
        panel.add(body, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createPreviewPanel() {
        RoundedPanel panel = new RoundedPanel(CARD, CARD_BORDER, 22);
        panel.setLayout(new BorderLayout(10, 12));
        panel.setBorder(new EmptyBorder(17, 18, 17, 18));
        panel.add(createSectionHeading("LISTING PREVIEW", "Fetched eBay page"), BorderLayout.NORTH);
        configurePagePreview();
        pagePreview.setBackground(Color.WHITE);
        JScrollPane previewScroll = createScrollPane(pagePreview, Color.WHITE);
        previewScroll.setBorder(BorderFactory.createLineBorder(CARD_BORDER));
        panel.add(previewScroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createSectionHeading(String heading, String subtitle) {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new javax.swing.BoxLayout(panel, javax.swing.BoxLayout.Y_AXIS));
        JLabel titleLabel = new JLabel(heading);
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        titleLabel.setForeground(CYAN);
        JLabel subtitleLabel = new JLabel(subtitle);
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        subtitleLabel.setForeground(MUTED);
        subtitleLabel.setBorder(new EmptyBorder(4, 0, 0, 0));
        panel.add(titleLabel);
        panel.add(subtitleLabel);
        return panel;
    }

    private JLabel createFieldLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Segoe UI", Font.BOLD, 10));
        label.setForeground(MUTED);
        return label;
    }

    private void styleField(JTextField field) {
        field.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        field.setBackground(CARD_ALT);
        field.setForeground(TEXT);
        field.setCaretColor(CYAN);
        field.setSelectionColor(new Color(42, 115, 175));
        field.setSelectedTextColor(Color.WHITE);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER),
                new EmptyBorder(9, 11, 9, 11)));
    }

    private void styleDetail(JLabel label, Color color) {
        label.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        label.setForeground(color);
        label.setBorder(new EmptyBorder(7, 10, 7, 10));
    }

    private void styleButton(JButton button) {
        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        button.setForeground(Color.WHITE);
        button.setToolTipText(button == analyzeLocalImagesButton
                ? "Analyze up to five photos saved on your computer"
                : "Fetch an eBay listing and analyze its photos");
        button.setBorder(new EmptyBorder(12, 17, 12, 17));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setOpaque(false);
        button.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
    }

    private JScrollPane createScrollPane(JComponent view, Color background) {
        JScrollPane scrollPane = new JScrollPane(view);
        scrollPane.setBackground(background);
        scrollPane.getViewport().setBackground(background);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return scrollPane;
    }

    private void installTheme() {
        UIManager.put("Panel.background", BACKGROUND_TOP);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("TextField.background", CARD_ALT);
        UIManager.put("TextField.foreground", TEXT);
        UIManager.put("TextField.caretForeground", CYAN);
        UIManager.put("TextField.selectionBackground", new Color(42, 115, 175));
        UIManager.put("TextField.selectionForeground", Color.WHITE);
        UIManager.put("TextPane.background", CARD_ALT);
        UIManager.put("TextPane.foreground", TEXT);
        UIManager.put("ScrollPane.background", CARD);
        UIManager.put("SplitPane.background", BACKGROUND_BOTTOM);
        UIManager.put("Button.background", BLUE);
        UIManager.put("Button.foreground", Color.WHITE);
    }

    private void configurePagePreview() {
        pagePreview.setEditable(false);
        pagePreview.setContentType("text/html");
        pagePreview.setText("<html><body style='font-family:sans-serif;color:#53657a;padding:28px'>"
                + "<h2 style='color:#172b4d'>Listing preview</h2>"
                + "<p>Your eBay page will appear here after you analyze a listing.</p>"
                + "</body></html>");
    }

    private void analyzeListing(ActionEvent event) {
        String url = listingUrl.getText().trim();
        String endpoint = ollamaUrl.getText().trim();
        String model = modelName.getText().trim();
        String manualReference = manualReferencePrice.getText().trim();
        if (url.isEmpty()) {
            status.setText("Enter an eBay listing URL.");
            return;
        }
        if (model.isEmpty()) {
            status.setText("Enter the name of an installed Ollama vision model.");
            return;
        }
        if (!manualReference.isEmpty() && !PriceValueAssessment.isValidReference(manualReference)) {
            status.setText("Enter a valid positive manual market value, such as 120 or USD 120.");
            return;
        }

        setAnalysisButtonsEnabled(false);
        status.setText("Loading listing, checking active eBay prices, and analyzing its images...");
        visualAssessment.setText("Analysis in progress...");
        new SwingWorker<AnalysisResult, Void>() {
            @Override
            protected AnalysisResult doInBackground() throws Exception {
                Listing listing = listingProvider.fetch(URI.create(url));
                List<String> comparablePrices = new ArrayList<>();
                Exception priceSearchError = null;
                try {
                    comparablePrices = priceComparer.findComparablePrices(listing);
                } catch (java.io.IOException exception) {
                    priceSearchError = exception;
                }
                String priceAssessment = PriceValueAssessment.evaluate(
                        listing.price,
                        comparablePrices,
                        manualReference,
                        priceSearchError);

                String assessment;
                try {
                    assessment = ollamaClient.assessCondition(listing, endpoint, model);
                } catch (Exception exception) {
                    return new AnalysisResult(listing, priceAssessment, null, exception);
                }
                return new AnalysisResult(listing, priceAssessment, assessment, null);
            }

            @Override
            protected void done() {
                setAnalysisButtonsEnabled(true);
                try {
                    AnalysisResult result = get();
                    showListing(result.listing);
                    valueAssessment.setText("<html><div style='width:310px'>"
                            + Listing.htmlEscape(result.priceAssessment).replace("\n", "<br>")
                            + "</div></html>");
                    if (result.assessmentError != null) {
                        visualAssessment.setText(
                                "The listing was loaded, but Ollama analysis failed:\n"
                                        + result.assessmentError.getMessage()
                                        + "\n\nCheck that Ollama is running, the model is installed, "
                                        + "and the model supports images.");
                        status.setText("Listing loaded; visual analysis did not complete.");
                    } else {
                        visualAssessment.setText(result.assessment);
                        status.setText("Listing loaded. Visual condition is an AI estimate, not a guarantee.");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    status.setText("The listing request was interrupted.");
                } catch (ExecutionException exception) {
                    String message = exception.getCause() == null
                            ? exception.getMessage()
                            : exception.getCause().getMessage();
                    status.setText("Could not load listing: " + message);
                    visualAssessment.setText("No visual assessment is available.");
                } catch (IllegalArgumentException exception) {
                    status.setText("Enter a valid eBay listing URL.");
                }
            }
        }.execute();
    }

    private void analyzeLocalImages(ActionEvent event) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose product photos to analyze");
        chooser.setMultiSelectionEnabled(true);
        chooser.setFileFilter(new FileNameExtensionFilter(
                "Image files (*.jpg, *.jpeg, *.png, *.webp)",
                "jpg", "jpeg", "png", "webp"));
        if (chooser.showOpenDialog(window) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File[] selectedFiles = chooser.getSelectedFiles();
        if (selectedFiles.length == 0 && chooser.getSelectedFile() != null) {
            selectedFiles = new File[] { chooser.getSelectedFile() };
        }
        if (selectedFiles.length == 0) {
            status.setText("Choose at least one product photo.");
            return;
        }
        if (selectedFiles.length > OllamaClient.MAX_IMAGES) {
            status.setText("Choose no more than " + OllamaClient.MAX_IMAGES + " photos at a time.");
            return;
        }

        String endpoint = ollamaUrl.getText().trim();
        String model = modelName.getText().trim();
        if (model.isEmpty()) {
            status.setText("Enter the name of an installed Ollama vision model.");
            return;
        }
        List<Path> imagePaths = new ArrayList<>();
        for (File file : selectedFiles) {
            imagePaths.add(file.toPath());
        }

        setAnalysisButtonsEnabled(false);
        status.setText("Sending " + imagePaths.size() + " local photo(s) to Ollama...");
        visualAssessment.setText("Analysis in progress...");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return ollamaClient.assessLocalImages(imagePaths, endpoint, model);
            }

            @Override
            protected void done() {
                setAnalysisButtonsEnabled(true);
                try {
                    visualAssessment.setText(get());
                    status.setText("Local photos analyzed. This estimate is not linked to eBay listing details.");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    status.setText("The image analysis was interrupted.");
                    visualAssessment.setText("No visual assessment is available.");
                } catch (ExecutionException exception) {
                    String message = exception.getCause() == null
                            ? exception.getMessage()
                            : exception.getCause().getMessage();
                    status.setText("Ollama image analysis failed: " + message);
                    visualAssessment.setText("No visual assessment is available.");
                }
            }
        }.execute();
    }

    private void setAnalysisButtonsEnabled(boolean enabled) {
        analyzeButton.setEnabled(enabled);
        analyzeLocalImagesButton.setEnabled(enabled);
    }

    private void showListing(Listing listing) {
        title.setText("<html><div style='width:320px'>" + Listing.htmlEscape(listing.title) + "</div></html>");
        price.setText("Price: " + listing.valueOrUnknown(listing.price));
        seller.setText("Seller: " + listing.valueOrUnknown(listing.seller));
        sellerRating.setText("Seller rating: " + listing.valueOrUnknown(listing.sellerRating));
        condition.setText("Listed condition: " + listing.valueOrUnknown(listing.condition));
        productRating.setText("Product rating: " + listing.valueOrUnknown(listing.productRating));
        try {
            HTMLEditorKit kit = new HTMLEditorKit();
            HTMLDocument document = (HTMLDocument) kit.createDefaultDocument();
            document.setBase(listing.url.toURL());
            pagePreview.setEditorKit(kit);
            pagePreview.setDocument(document);
            pagePreview.setText(listing.html);
            pagePreview.setCaretPosition(0);
        } catch (Exception exception) {
            pagePreview.setText("Listing data was extracted, but the page preview could not be rendered: "
                    + exception.getMessage());
        }
    }

    private static final class AnalysisResult {
        private final Listing listing;
        private final String priceAssessment;
        private final String assessment;
        private final Exception assessmentError;

        private AnalysisResult(
                Listing listing,
                String priceAssessment,
                String assessment,
                Exception assessmentError) {
            this.listing = listing;
            this.priceAssessment = priceAssessment;
            this.assessment = assessment;
            this.assessmentError = assessmentError;
        }
    }

    private static final class GradientPanel extends JPanel {
        private GradientPanel() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setPaint(new GradientPaint(0, 0, BACKGROUND_TOP, 0, getHeight(), BACKGROUND_BOTTOM));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class RoundedPanel extends JPanel {
        private final Color fill;
        private final Color outline;
        private final int radius;

        private RoundedPanel(Color fill, Color outline, int radius) {
            this.fill = fill;
            this.outline = outline;
            this.radius = radius;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D shape = new RoundRectangle2D.Float(
                    0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, radius, radius);
            g.setColor(fill);
            g.fill(shape);
            g.setColor(outline);
            g.draw(shape);
            g.dispose();
        }
    }

    private static final class GlossyButton extends JButton {
        private final Color top;
        private final Color bottom;

        private GlossyButton(String text, Color top, Color bottom) {
            super(text);
            this.top = top;
            this.bottom = bottom;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D shape = new RoundRectangle2D.Float(
                    0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, getHeight(), getHeight());
            Color upper = isEnabled() ? top : new Color(78, 96, 116);
            Color lower = isEnabled() ? bottom : new Color(57, 72, 90);
            if (getModel().isPressed()) {
                Color swap = upper;
                upper = lower;
                lower = swap;
            } else if (getModel().isRollover()) {
                upper = upper.brighter();
                lower = lower.brighter();
            }

            g.setPaint(new GradientPaint(0, 0, upper, 0, getHeight(), lower));
            g.fill(shape);
            g.clip(shape);
            g.setPaint(new GradientPaint(
                    0, 1, new Color(255, 255, 255, 105),
                    0, Math.max(2, getHeight() * 0.68f),
                    new Color(255, 255, 255, 0)));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setClip(null);
            g.setColor(new Color(220, 246, 255, isEnabled() ? 105 : 35));
            g.draw(shape);
            if (isFocusOwner()) {
                g.setColor(new Color(CYAN.getRed(), CYAN.getGreen(), CYAN.getBlue(), 135));
                g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, getHeight(), getHeight());
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
