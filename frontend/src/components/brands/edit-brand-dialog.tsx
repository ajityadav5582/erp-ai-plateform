"use client";

import { useEffect, useState } from "react";
import { Loader2, Tag } from "lucide-react";
import { toast } from "sonner";
import { useUpdateBrandMutation, type Brand } from "@/services/brand.service";
import { getApiErrorMessage } from "@/services/error-handler";

import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";

interface EditBrandDialogProps {
  brand: Brand | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onSuccess?: () => void;
}

export function EditBrandDialog({
  brand,
  open,
  onOpenChange,
  onSuccess,
}: EditBrandDialogProps) {
  const [updateBrand, { isLoading }] = useUpdateBrandMutation();
  const [name, setName] = useState("");
  const [code, setCode] = useState("");
  const [description, setDescription] = useState("");
  const [isActive, setIsActive] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (brand) {
      setName(brand.name);
      setCode(brand.code ?? "");
      setDescription(brand.description ?? "");
      setIsActive(brand.isActive);
      setError(null);
    }
  }, [brand]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!brand) return;
    setError(null);

    if (!name.trim()) {
      setError("Brand name is required");
      return;
    }

    try {
      await updateBrand({
        id: brand.id,
        data: {
          name: name.trim(),
          code: code.trim() || undefined,
          description: description.trim() || undefined,
          isActive,
        },
      }).unwrap();

      toast.success(`Brand "${name}" updated successfully!`);
      onOpenChange(false);
      if (onSuccess) onSuccess();
    } catch (err) {
      setError(getApiErrorMessage(err, "Failed to update brand"));
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <div className="flex items-center gap-2.5">
            <div className="flex size-9 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <Tag className="size-5" />
            </div>
            <div>
              <DialogTitle className="text-base font-bold">Edit Brand</DialogTitle>
              <DialogDescription className="text-xs">
                Update brand details for {brand?.name}
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        <form onSubmit={handleSubmit} className="space-y-4 py-2">
          {error && (
            <div className="rounded-lg border border-destructive/20 bg-destructive/10 p-3 text-xs text-destructive">
              {error}
            </div>
          )}

          <div className="space-y-1.5">
            <Label htmlFor="edit-brand-name" className="text-xs font-medium">
              Brand Name <span className="text-destructive">*</span>
            </Label>
            <Input
              id="edit-brand-name"
              value={name}
              onChange={(e) => setName(e.target.value)}
              disabled={isLoading}
              required
              className="text-xs"
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="edit-brand-code" className="text-xs font-medium text-muted-foreground">
              Brand Code (Optional)
            </Label>
            <Input
              id="edit-brand-code"
              value={code}
              onChange={(e) => setCode(e.target.value)}
              disabled={isLoading}
              className="font-mono text-xs uppercase"
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="edit-brand-desc" className="text-xs font-medium text-muted-foreground">
              Description (Optional)
            </Label>
            <Input
              id="edit-brand-desc"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              disabled={isLoading}
              className="text-xs"
            />
          </div>

          <div className="flex items-center justify-between rounded-lg border border-border/80 bg-muted/20 p-3">
            <div className="space-y-0.5">
              <Label htmlFor="brand-status" className="text-xs font-medium">
                Active Status
              </Label>
              <p className="text-[11px] text-muted-foreground">
                Inactive brands cannot be assigned to new items.
              </p>
            </div>
            <Switch
              id="brand-status"
              checked={isActive}
              onCheckedChange={setIsActive}
              disabled={isLoading}
            />
          </div>

          <DialogFooter className="gap-2 sm:gap-0 pt-2">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => onOpenChange(false)}
              disabled={isLoading}
            >
              Cancel
            </Button>
            <Button type="submit" size="sm" disabled={isLoading || !name.trim()}>
              {isLoading && <Loader2 className="mr-1.5 size-3.5 animate-spin" />}
              Save Changes
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

