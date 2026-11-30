import { CanActivate } from '@nestjs/common';

export class JwtGuard implements CanActivate {
    canActivate(): boolean {
        return true;
    }
}
